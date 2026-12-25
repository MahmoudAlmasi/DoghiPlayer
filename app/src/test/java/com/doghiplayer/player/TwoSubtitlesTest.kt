package com.doghiplayer.player

import android.text.Spanned
import android.text.style.RelativeSizeSpan
import androidx.media3.common.MimeTypes
import androidx.media3.common.text.Cue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The second subtitle: read from a file, asked for its line, and drawn in one block with the first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TwoSubtitlesTest {

    private val persian = """
        1
        00:00:01,000 --> 00:00:03,000
        سلام دوست من

        2
        00:00:05,000 --> 00:00:07,500
        <i>خداحافظ</i>

    """.trimIndent()

    private fun read(text: String, mime: String = MimeTypes.APPLICATION_SUBRIP) = SecondSubtitle.read("x", text.toByteArray(), mime)

    private fun cue(text: String) = Cue.Builder().setText(text).build()

    @Test
    fun `each line shows from its start until its end`() {
        val file = checkNotNull(read(persian))
        assertNull(file.textAt(999))
        assertEquals("سلام دوست من", file.textAt(1_000))
        assertEquals("سلام دوست من", file.textAt(2_999))
        assertNull(file.textAt(3_000))
        assertEquals("خداحافظ", file.textAt(6_000))
        assertNull(file.textAt(90_000))
        assertNull(file.textAt(-5_000))
    }

    @Test
    fun `an SSA and a WebVTT file are read too`() {
        val ssa = "[Script Info]\nScriptType: v4.00+\n\n[Events]\n" +
            "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,Guten Tag\n"
        assertEquals("Guten Tag", checkNotNull(read(ssa, MimeTypes.TEXT_SSA)).textAt(2_000))
        val vtt = "WEBVTT\n\n00:01.000 --> 00:03.000\nHallo\n"
        assertEquals("Hallo", checkNotNull(read(vtt, MimeTypes.TEXT_VTT)).textAt(2_000))
    }

    @Test
    fun `garbage gives no subtitle and does not throw`() {
        val garbage = listOf(ByteArray(0), byteArrayOf(0), ByteArray(4_000) { (it * 31).toByte() }, "1\n00:00:99 --> x\n\n\n-->".toByteArray(), "<html>404</html>".toByteArray())
        for (bytes in garbage) for (mime in listOf(MimeTypes.APPLICATION_SUBRIP, MimeTypes.TEXT_SSA, MimeTypes.TEXT_VTT, "image/png", "")) {
            assertNull(SecondSubtitle.read("x", bytes, mime))
        }
    }

    @Test
    fun `a Persian file is known by its letters`() {
        assertTrue(checkNotNull(read(persian)).rightToLeft)
        assertFalse(checkNotNull(read("1\n00:00:01,000 --> 00:00:03,000\nGuten Tag\n")).rightToLeft)
    }

    @Test
    fun `the two are one block, the upper one smaller`() {
        val both = TwoSubtitles.over(listOf(cue("Guten Tag")), "سلام", secondBelow = true).single().text as Spanned
        assertEquals("Guten Tag\nسلام", both.toString())
        val small = both.getSpans(0, both.length, RelativeSizeSpan::class.java).single()
        assertEquals(TwoSubtitles.UPPER_SIZE, small.sizeChange, 0f)
        assertEquals(0 to 9, both.getSpanStart(small) to both.getSpanEnd(small))
        assertEquals("سلام\nGuten Tag", TwoSubtitles.over(listOf(cue("Guten Tag")), "سلام", secondBelow = false).single().text.toString())
    }

    @Test
    fun `with nothing said by the second the first is left as it is`() {
        val main = listOf(cue("Guten Tag"))
        assertSame(main, TwoSubtitles.over(main, null, true))
        assertSame(main, TwoSubtitles.over(main, " ", true))
        assertEquals("سلام", TwoSubtitles.over(emptyList(), "سلام", true).single().text.toString())
    }

    @Test
    fun `a line placed at the top of the picture keeps its place and the second gets its own`() {
        val sign = Cue.Builder().setText("Berlin").setLine(0.1f, Cue.LINE_TYPE_FRACTION).build()
        val both = TwoSubtitles.over(listOf(sign), "برلین", true)
        assertEquals(2, both.size)
        assertSame(sign, both.first())
        assertNotNull(both.last().text)
    }

    @Test
    fun `the words are there in the three languages`() {
        for (tag in listOf("fa", "de", "en", "pt-BR", "")) {
            val words = TwoSubtitleWords.of(tag)
            assertTrue(words.find("A", "B").let { "A" in it && "B" in it })
            assertTrue("A" in words.only("A"))
        }
        assertEquals("دو زیرنویس", TwoSubtitleWords.of("fa").heading)
    }
}
