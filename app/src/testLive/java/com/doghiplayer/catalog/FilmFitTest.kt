package com.doghiplayer.catalog

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import androidx.media3.common.C
import com.doghiplayer.online.SubtitleTarget
import com.doghiplayer.player.ExternalSubtitle
import com.doghiplayer.player.OpenSubtitleSource
import com.doghiplayer.player.SecondSubtitle
import com.doghiplayer.player.SpeechFrames
import com.doghiplayer.player.SpeechTimeline
import com.doghiplayer.player.SubtitlePlacer
import com.doghiplayer.player.VoicePitch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.file.Files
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
            val name = sound.nameWithoutExtension + ".mkv"
            val all = open.search(SubtitleTarget(name, 1)).orEmpty()
            for (language in listOf("fa", "de", "en")) {
                val ranked = OpenSubtitleSource.ranked(all, language, name)
                tell("  $language: ${ranked.size} listed")
                for ((index, entry) in ranked.take(6).withIndex()) {
                    val read = open.fetch(entry)?.let { SecondSubtitle.read(language, it.readBytes(), ExternalSubtitle.MIME_SUBRIP) } ?: continue
                    // Looked at every ten seconds, as while watching from the start.
                    val placer = SubtitlePlacer()
                    var first: Long? = null
                    val track = ArrayList<String>()
                    for (now in 60_000L..lengthMs step 10_000) {
                        // Only what was heard by then: the later bins are not looked at.
                        placer.look(heard, read.lines, now)?.let { placer.take(it, now) }
                        if (first == null && placer.place != null) first = now
                        if (now % 600_000 == 0L) track += "${now / 60_000}:" + (placer.place?.let { "%+.1f".format((now - it.toSubtitle(now)) / 1000.0) } ?: "-")
                    }
                    tell("    #${index + 1} ${entry.name.replace('\n', ' ').take(50)}: placed after ${first?.div(1000)} s; by minute ${track.joinToString("  ")}")
                    tried++
                    if (first != null) placed++
                }
            }
        }
        tell("placed $placed of $tried")
        assertTrue(placed > 0)
    }}
