package com.tmplayer.doghi

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import androidx.media3.common.C
import com.tmplayer.online.SubtitleTarget
import com.tmplayer.player.ExternalSubtitle
import com.tmplayer.player.OpenSubtitleSource
import com.tmplayer.player.SecondSubtitle
import com.tmplayer.player.SpeechFrames
import com.tmplayer.player.SpeechTimeline
import com.tmplayer.player.SubtitleFit
import com.tmplayer.player.VoicePitch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.file.Files
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Real subtitles over the sound of real public domain films, which the workflow puts in
 * build/films as 16 bit stereo at 48 kHz: what a viewer would see after a minute, two, three.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilmFitTest {
    private val films = File("../build/films")

    private fun tell(line: String) = File("../build/device-test/review").apply { mkdirs() }.resolve("doghi-films.txt").appendText(line + "\n")

    private fun listen(sound: File): SpeechTimeline {
        val lengthMs = sound.length() / 4 / 48
        val heard = SpeechTimeline(lengthMs)
        val env = OrtEnvironment.getEnvironment()
        env.createSession(File(films, "silero_vad.onnx").path).use { model ->
            var h = Array(2) { Array(1) { FloatArray(64) } }
            var c = Array(2) { Array(1) { FloatArray(64) } }
            var before = FloatArray(SpeechFrames.FRAME)
            val frames = SpeechFrames(48_000, 2, C.ENCODING_PCM_16BIT, {}) { at, frame ->
                OnnxTensor.createTensor(env, FloatBuffer.wrap(frame), longArrayOf(1, 512)).use { x ->
                    OnnxTensor.createTensor(env, h).use { hh ->
                        OnnxTensor.createTensor(env, c).use { cc ->
                            model.run(mapOf("x" to x, "h" to hh, "c" to cc)).use { out ->
                                @Suppress("UNCHECKED_CAST")
                                val likelihood = (out[0].value as Array<FloatArray>)[0][0]
                                @Suppress("UNCHECKED_CAST")
                                h = out[1].value as Array<Array<FloatArray>>
                                @Suppress("UNCHECKED_CAST")
                                c = out[2].value as Array<Array<FloatArray>>
                                heard.put(at + SpeechFrames.FRAME_MS / 2, likelihood, if (likelihood > 0.6f) VoicePitch.of(before + frame) else 0)
                            }
                        }
                    }
                }
                before = frame
            }
            val chunk = ByteArray(48_000 / 50 * 4)
            var at = 0L
            sound.inputStream().buffered(1 shl 20).use { input ->
                while (true) {
                    val read = input.readNBytes(chunk, 0, chunk.size)
                    if (read <= 0) break
                    frames.put(ByteBuffer.wrap(chunk, 0, read).order(ByteOrder.nativeOrder()), at)
                    at += read / 4 * 1_000_000L / 48_000
                }
            }
        }
        return heard
    }

    @Test
    fun `subtitles found for real films are laid on their voices`() = runBlocking {
        val sounds = films.listFiles { file -> file.extension == "pcm" }?.sorted().orEmpty()
        assumeTrue(sounds.isNotEmpty())
        val open = OpenSubtitleSource({ Files.createTempDirectory("subs").toFile() })
        var tried = 0
        var placed = 0
        for (sound in sounds) {
            val started = System.nanoTime()
            val heard = listen(sound)
            val lengthMs = sound.length() / 4 / 48
            val speech = (0 until heard.bins).count { heard.at(it) > 50 } * 100 / heard.bins
            tell("=== ${sound.nameWithoutExtension}: ${lengthMs / 60_000} min, speech in $speech%, listened in ${(System.nanoTime() - started) / 1_000_000_000} s")
            val pitches = (0 until lengthMs step 2_000).map { heard.pitch(it, it + 2_000) }.filter { it > 0 }
            tell("    voices: ${pitches.count { it < 165 }} low, ${pitches.count { it >= 165 }} high")
            // Only times, for working out the thresholds elsewhere: two bits for each bin of what was heard.
            val packed = ByteArray(heard.bins / 4 + 1)
            for (bin in 0 until heard.bins) packed[bin / 4] = (packed[bin / 4].toInt() or ((heard.at(bin).coerceIn(0, 99) / 25) shl (bin % 4 * 2))).toByte()
            java.util.Base64.getEncoder().encodeToString(packed).chunked(4_000).forEach { tell("@heard ${sound.nameWithoutExtension} $it") }
            val name = sound.nameWithoutExtension + ".mkv"
            val all = open.search(SubtitleTarget(name, 1)).orEmpty()
            for (language in listOf("fa", "de", "en")) {
                val ranked = OpenSubtitleSource.ranked(all, language, name)
                tell("  $language: ${ranked.size} listed")
                for ((index, entry) in ranked.take(6).withIndex()) {
                    val read = open.fetch(entry)?.let { SecondSubtitle.read(language, it.readBytes(), ExternalSubtitle.MIME_SUBRIP) } ?: continue
                    read.lines.joinToString(",") { "${it.startUs / 1000}:${(it.endUs - it.startUs) / 1000}:${it.text.length}" }.chunked(4_000)
                        .forEach { tell("@lines ${sound.nameWithoutExtension} $language$index $it") }
                    val whole = SubtitleFit.find(heard, read.lines, 0, lengthMs) ?: continue
                    tell("    #${index + 1} ${entry.name.take(60)}: last line ${read.endMs / 60_000} min, covers ${OpenSubtitleSource.covers(read.endMs, lengthMs)}; whole film ${show(whole)}")
                    // As it would go while watching from the start: when is it placed, and where.
                    val first = (60_000L..900_000L step 15_000).firstNotNullOfOrNull { until ->
                        SubtitleFit.find(heard, read.lines, maxOf(0, until - WINDOW), until)?.takeIf { it.sure }?.let { until to it }
                    }
                    tell("        first sure after ${first?.let { "${it.first / 1000} s: ${show(it.second)}" }}")
                    val later = (10L..lengthMs / 60_000 step 10).map { minute ->
                        minute to SubtitleFit.find(heard, read.lines, maxOf(0, minute * 60_000 - WINDOW), minute * 60_000)
                    }
                    tell("        by minute: " + later.joinToString("  ") { (minute, found) -> "$minute:" + (found?.let { (if (it.sure) "" else "?") + at(it, minute) } ?: "-") })
                    tried++
                    if (first != null) placed++
                }
            }
        }
        tell("placed $placed of $tried")
        assertTrue(placed > 0)
    }

    /** The same subtitle moved and stretched is brought back to where it was. */
    @Test
    fun `a moved subtitle is moved back`() = runBlocking {
        val sound = films.listFiles { file -> file.extension == "pcm" }?.sorted()?.firstOrNull()
        assumeTrue(sound != null)
        val heard = listen(checkNotNull(sound))
        val lengthMs = sound.length() / 4 / 48
        val open = OpenSubtitleSource({ Files.createTempDirectory("subs").toFile() })
        val name = sound.nameWithoutExtension + ".mkv"
        val read = OpenSubtitleSource.ranked(open.search(SubtitleTarget(name, 1)).orEmpty(), "en", name).take(6)
            .mapNotNull { entry -> open.fetch(entry)?.let { SecondSubtitle.read("en", it.readBytes(), ExternalSubtitle.MIME_SUBRIP) } }
            .mapNotNull { file -> SubtitleFit.find(heard, file.lines, 0, lengthMs)?.let { file to it } }
            .maxByOrNull { it.second.agrees } ?: return@runBlocking
        val (file, own) = read
        for ((shift, rate) in listOf(7_300L to 1.0, -12_800L to 1.0, 31_000L to 1.0, 0L to 23.976 / 25, 2_500L to 25 / 23.976)) {
            val moved = file.lines.map { SecondSubtitle.Line(((it.startUs / 1000 * rate).toLong() + shift) * 1000, ((it.endUs / 1000 * rate).toLong() + shift) * 1000, it.text) }
            val until = 20 * 60_000L
            val found = checkNotNull(SubtitleFit.find(heard, moved, until - WINDOW, until))
            val probe = until - WINDOW / 2
            val originally = own.place.toSubtitle(probe)
            val now = ((found.place.toSubtitle(probe) - shift) / rate).toLong()
            tell("moved by $shift ms at speed ${"%.4f".format(rate)}: found ${show(found)}, ${now - originally} ms from its own place")
            if (found.sure) assertTrue(abs(now - originally) < 1_000)
        }
    }

    private fun show(found: SubtitleFit.Found) =
        "${"%+.2f".format(found.place.shiftMs / 1000.0)} s x${"%.4f".format(found.place.rate)} agrees ${"%.2f".format(found.agrees)} lead ${"%.2f".format(found.lead)} lines ${found.lines}${if (found.sure) "" else " (not sure)"}"

    private fun at(found: SubtitleFit.Found, minute: Long): String {
        val middle = minute * 60_000 - 150_000
        return "%+.1f".format((middle - found.place.toSubtitle(middle)) / 1000.0)
    }

    private companion object {
        const val WINDOW = 600_000L
    }
}
