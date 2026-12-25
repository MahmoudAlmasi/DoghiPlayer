package com.doghiplayer.player

import androidx.media3.common.C
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A subtitle laid over the speech heard in the video. */
class SubtitleFitTest {
    private val lengthMs = 1_200_000L

    /** Lines as people speak: short gaps, long gaps, long lines and short ones. */
    private fun talk(seed: Int): List<SecondSubtitle.Line> {
        val random = Random(seed)
        val lines = ArrayList<SecondSubtitle.Line>()
        var at = 5_000L
        while (at < lengthMs - 10_000) {
            val length = random.nextLong(700, 4_000)
            lines += SecondSubtitle.Line(at * 1000, (at + length) * 1000, "x".repeat((length * 15 / 1000).toInt()))
            at += length + if (random.nextInt(10) == 0) random.nextLong(8_000, 30_000) else random.nextLong(100, 3_000)
        }
        return lines
    }

    private fun heard(lines: List<SecondSubtitle.Line>, fromMs: Long, toMs: Long): SpeechTimeline {
        val random = Random(9)
        val out = SpeechTimeline(lengthMs)
        var at = fromMs
        while (at < toMs) {
            val said = lines.any { at * 1000 in it.startUs until it.endUs }
            val right = random.nextInt(100) < 78
            out.put(at, if (said == right) 0.9f else 0.1f)
            at += SpeechTimeline.BIN_MS
        }
        return out
    }

    private fun moved(lines: List<SecondSubtitle.Line>, shiftMs: Long, rate: Double = 1.0) =
        lines.map { SecondSubtitle.Line(((it.startUs - shiftMs * 1000) / rate).toLong(), ((it.endUs - shiftMs * 1000) / rate).toLong(), it.text) }

    @Test
    fun `a shift is found and is sure`() {
        val spoken = talk(1)
        val heard = heard(spoken, 100_000, 340_000)
        for (shift in listOf(0L, 2_400L, -7_000L, 41_000L, -55_000L)) {
            val found = checkNotNull(SubtitleFit.find(heard, moved(spoken, shift), 0, lengthMs))
            assertTrue("$shift: $found", found.sure(4f) && abs(found.place.shiftMs - shift) <= 120)
            assertEquals(1.0, found.place.rate, 0.0)
        }
    }

    @Test
    fun `a subtitle made for television's speed is stretched`() {
        val spoken = talk(2)
        val found = checkNotNull(SubtitleFit.find(heard(spoken, 200_000, 700_000), moved(spoken, 1_500, 25 / 23.976), 0, lengthMs))
        assertTrue("$found", found.sure(3f))
        assertEquals(25 / 23.976, found.place.rate, 0.003)
        assertEquals(1_500.0, found.place.shiftMs.toDouble(), 900.0)
    }

    /** Everything a viewer would see from [fromMs] on, looked at every ten seconds. */
    private fun watch(heard: (Long) -> SpeechTimeline, lines: List<SecondSubtitle.Line>, fromMs: Long, toMs: Long): SubtitlePlacer {
        val placer = SubtitlePlacer()
        for (now in fromMs + 60_000..toMs step 10_000) placer.look(heard(now), lines, now)?.let { placer.take(it, now) }
        return placer
    }

    @Test
    fun `a subtitle of another video is hardly ever placed`() {
        val heard = heard(talk(3), 0, 600_000)
        val placed = (10..25).count { seed -> watch({ heard }, talk(seed), 0, 600_000).place != null }
        assertTrue("$placed of 16", placed <= 2)
    }

    @Test
    fun `its own subtitle is placed, and follows the video over a cut`() {
        val spoken = talk(4)
        val heard = SpeechTimeline(lengthMs)
        // Eight seconds were cut out of the video at five minutes.
        val whole = heard(spoken, 0, lengthMs)
        for (bin in 0 until whole.bins - 200) heard.put(bin * 40L, whole.at(if (bin < 7_500) bin else bin + 200) / 100f)
        assertEquals(0.0, watch({ heard }, spoken, 0, 290_000).place?.shiftMs?.toDouble() ?: 99.0, 0.3e3)
        assertEquals(-8_000.0, watch({ heard }, spoken, 0, 700_000).place?.shiftMs?.toDouble() ?: 99.0, 0.3e3)
    }

    @Test
    fun `one doubtful look moves nothing`() {
        val placer = SubtitlePlacer()
        fun found(shift: Long, lead: Float) = SubtitleFit.Found(SubtitleFit.Place(shift), lead, 30, 120_000, 60_000)
        assertFalse(placer.take(found(9_000, 2.6f), 0))
        assertNull(placer.place)
        assertFalse(placer.take(found(9_100, 2.6f), 0))
        assertTrue(placer.take(found(9_000, 2.6f), 0))
        assertFalse(placer.take(found(-20_000, 3f), 0))
        assertEquals(9_000L, placer.place?.shiftMs)
        assertTrue(placer.take(found(9_900, 2.6f), 0))
        assertTrue(placer.take(found(-20_000, 5f), 0))
        assertEquals(-20_000L, placer.place?.shiftMs)
    }

    @Test
    fun `nothing heard, no lines or garbage times place nothing`() {
        assertNull(SubtitleFit.find(SpeechTimeline(lengthMs), talk(1), 0, lengthMs))
        val heard = heard(talk(1), 0, 200_000)
        assertNull(SubtitleFit.find(heard, emptyList(), 0, lengthMs))
        assertNull(SubtitleFit.find(heard, talk(1), 5_000, 5_000))
        val odd = listOf(SecondSubtitle.Line(Long.MAX_VALUE / 2, Long.MAX_VALUE / 2 + 1, "x"), SecondSubtitle.Line(-5_000_000, -4_000_000, ""))
        assertFalse(SubtitleFit.find(heard, odd, 0, lengthMs)?.sure(0f) == true)
        heard.put(-1, 1f)
        heard.put(Long.MAX_VALUE, 1f)
    }

    @Test
    fun `a place maps there and back`() {
        val place = SubtitleFit.Place(2_000, 25 / 23.976)
        assertEquals(600_000.0, place.toVideo(place.toSubtitle(600_000)).toDouble(), 3.0)
    }

    @Test
    fun `the sound of any shape becomes frames at their moments`() {
        for ((rate, channels, encoding) in listOf(Triple(48_000, 2, C.ENCODING_PCM_16BIT), Triple(44_100, 1, C.ENCODING_PCM_FLOAT), Triple(48_000, 6, C.ENCODING_PCM_24BIT), Triple(8_000, 1, C.ENCODING_PCM_16BIT))) {
            val got = ArrayList<Pair<Long, FloatArray>>()
            var jumps = 0
            val frames = SpeechFrames(rate, channels, encoding, { jumps++ }) { at, frame -> got += at to frame }
            val width = when (encoding) { C.ENCODING_PCM_16BIT -> 2; C.ENCODING_PCM_24BIT -> 3; else -> 4 }
            val part = rate / 50
            for (block in 0 until 50) {
                val bytes = ByteBuffer.allocate(part * channels * width).order(ByteOrder.nativeOrder())
                for (sample in 0 until part) for (channel in 0 until channels) {
                    // Of surround sound only the centre carries the tone here.
                    val value = if (channels < 3 || channel == 2) sin(2 * PI * 200 * (block * part + sample) / rate).toFloat() * 0.5f else 0f
                    when (width) {
                        2 -> bytes.putShort((value * 32_767).toInt().toShort())
                        3 -> (value * 8_388_607).toInt().let { bytes.put(it.toByte()).put((it shr 8).toByte()).put((it shr 16).toByte()) }
                        else -> bytes.putFloat(value)
                    }
                }
                bytes.flip()
                frames.put(bytes, 60_000_000L + block * 20_000L)
                assertEquals(0, bytes.position())
            }
            assertEquals(1, jumps)
            assertEquals(31, got.size)
            assertEquals(60_000L, got.first().first)
            assertEquals(60_000L + 30 * 32, got.last().first)
            assertEquals("$rate $channels", 200.0, VoicePitch.of(got[4].second + got[5].second).toDouble(), 8.0)
        }
    }

    @Test
    fun `sound of an unknown kind is left alone, and silence has no pitch`() {
        assertFalse(SpeechFrames(48_000, 2, C.ENCODING_AC3, {}) { _, _ -> error("no frame") }.readable)
        assertEquals(0, VoicePitch.of(FloatArray(1_024)))
        val noise = Random(1)
        assertEquals(0, VoicePitch.of(FloatArray(1_024) { noise.nextFloat() - 0.5f }))
    }
}
