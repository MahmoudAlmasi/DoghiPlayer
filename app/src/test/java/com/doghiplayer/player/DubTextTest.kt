package com.doghiplayer.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the Persian voice says of a subtitle, how fast and when. */
class DubTextTest {
    private fun line(startMs: Long, endMs: Long, text: String = "سلام") = SecondSubtitle.Line(startMs * 1000, endMs * 1000, text)

    @Test
    fun `only what is spoken is said`() {
        assertEquals("سلام دوست من", DubText.spoken("- سلام\n- دوست من"))
        assertEquals("برو", DubText.spoken("{\\an8}<i>برو</i> [صدای در]"))
        assertEquals("یک کتاب", DubText.spoken("يك كتاب"))
        for (nothing in listOf("", "♪", "[موسیقی]", "...", "زیرنویس از somebody", "www.example.com", "@channel", "(خنده)")) assertEquals(nothing, "", DubText.spoken(nothing))
        assertTrue(DubText.spoken("ا".repeat(5_000)).length <= 300)
    }

    @Test
    fun `Persian is told from Arabic and German`() {
        fun file(text: String) = SecondSubtitle("x", List(10) { line(it * 1_000L, it * 1_000L + 500, text) })
        assertTrue(DubText.isPersian(file("چطوری؟")))
        val oldKeyboard = List(10) { line(it * 1_000L, it * 1_000L + 500, if (it % 3 == 0) "چه مي كني" else "من مي دانم") }
        assertTrue(DubText.isPersian(SecondSubtitle("x", oldKeyboard)))
        assertFalse(DubText.isPersian(file("كيف حالك")))
        assertFalse(DubText.isPersian(file("Guten Tag")))
        assertFalse(DubText.isPersian(SecondSubtitle("x", emptyList())))
    }

    @Test
    fun `a long line in a short time is hurried, within bounds`() {
        assertEquals(1f, DubText.speed("سلام", 3_000), 0f)
        assertTrue(DubText.speed("ا".repeat(40), 2_500) > 1.2f)
        assertEquals(1.9f, DubText.speed("ا".repeat(300), 300), 0f)
    }

    @Test
    fun `a line may take until the next, and never no time at all`() {
        val lines = listOf(line(1_000, 2_000), line(2_800, 3_000), line(3_000, 3_010), line(9_000, 9_500))
        assertEquals(1_800, DubText.roomMs(lines, 0))
        assertEquals(1_510, DubText.roomMs(lines, 2))
        assertTrue(DubText.roomMs(lines, 3) > 500)
        assertEquals(300, DubText.roomMs(listOf(line(1_000, 1_001), line(1_001, 1_002)), 0))
    }

    @Test
    fun `lines come due once, in order, and a late one is let go`() {
        val lines = listOf(line(1_000, 2_000), line(2_000, 3_000), line(10_000, 11_000))
        assertEquals(-1, DubText.due(lines, 500, -1))
        assertEquals(0, DubText.due(lines, 1_100, -1))
        assertEquals(1, DubText.due(lines, 2_100, 0))
        assertEquals(-1, DubText.due(lines, 2_100, 1))
        assertEquals(1, DubText.due(lines, 3_500, -1))
        assertEquals(-1, DubText.due(lines, 9_000, -1))
        assertEquals(-1, DubText.due(emptyList(), 9_000, -1))
    }

    @Test
    fun `a low voice is a man's, a high one a woman's, and in between the last speaks on`() {
        assertEquals(0, DubText.voiceFor(110, 1))
        assertEquals(1, DubText.voiceFor(210, 0))
        assertEquals(1, DubText.voiceFor(165, 1))
        assertEquals(1, DubText.voiceFor(0, 1))
        assertEquals(0, DubText.voiceFor(0, 0))
    }

    @Test
    fun `the next minute is made ready, nearest first`() {
        val lines = listOf(line(1_000, 2_000), line(30_000, 31_000), line(200_000, 201_000))
        assertEquals(0, DubText.toMake(lines, 0, emptySet()))
        assertEquals(1, DubText.toMake(lines, 0, setOf(0)))
        assertEquals(-1, DubText.toMake(lines, 0, setOf(0, 1)))
        assertEquals(2, DubText.toMake(lines, 190_000, emptySet()))
    }
}
