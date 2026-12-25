package com.doghiplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementsTest {

    private fun text(post: String?) = AnnouncementRules.of(1, 0, post)?.text
    private fun sticky(post: String) = AnnouncementRules.of(1, 0, post)?.sticky

    @Test
    fun `a post that starts with the tag is a message, without the tag`() {
        assertEquals("Back at 9 tonight", text("#doghi Back at 9 tonight"))
        assertEquals("Back at 9 tonight", text("  #DOGHI: Back at 9 tonight  "))
        assertEquals("سلام به همه", text("#doghi سلام به همه"))
        assertEquals("سلام به همه", text("#دوقی سلام به همه"))
        assertEquals("on its own line", text("#doghi\non its own line"))
        assertEquals("marks before it", text("\u200F\u202B#doghi\u200F marks before it"))
    }

    @Test
    fun `an exclamation mark asks for OK`() {
        assertEquals(false, sticky("#doghi hello"))
        assertEquals(true, sticky("#doghi! hello"))
        assertEquals(true, sticky("#دوقی! سلام"))
        assertEquals("hello", text("#doghi! hello"))
        assertEquals("with a space before it", true, sticky("#doghi !! hello"))
        assertEquals("hello", text("#doghi !! hello"))
        assertEquals("only the tag's own mark counts", false, sticky("#doghi hello!"))
        assertEquals("hello!", text("#doghi hello!"))
    }

    @Test
    fun `every other post is not a message`() {
        for (post in listOf(null, "", " ", "#doghi", "#doghi!", "#doghi !", "#doghi \n ", "#doghiplayer is here", "#doghi_test hello", "#doghi2 x", "hello #doghi", "doghi hello", "#dogh hello", "#دوقیها سلام")) {
            assertNull("$post", AnnouncementRules.of(1, 0, post))
        }
    }

    @Test
    fun `long and wild texts are cut to what a screen can carry`() {
        val long = text("#doghi " + "word ".repeat(1_000))!!
        assertTrue("${long.length}", long.length <= AnnouncementRules.MAX_CHARS + 1)
        assertTrue(long.endsWith("…"))
        val lines = text("#doghi " + (1..30).joinToString("\n\n\n") { "line $it" })!!
        assertTrue(lines.lines().size <= AnnouncementRules.MAX_LINES)
        assertFalse("one blank line at most", lines.contains("\n\n\n"))
        assertEquals("a b", text("#doghi a\u0000\u0007 b"))
        val emoji = text("#doghi " + "x".repeat(AnnouncementRules.MAX_CHARS - 1) + "😀😀")!!
        assertFalse("no half emoji", emoji.dropLast(1).last().isHighSurrogate())
    }

    @Test
    fun `a message is news for two days, by Telegram's clock`() {
        assertTrue(AnnouncementRules.isFresh(1_000, 1_000))
        assertTrue("a device whose clock is behind", AnnouncementRules.isFresh(2_000, 1_000))
        assertTrue(AnnouncementRules.isFresh(0, AnnouncementRules.FRESH_SECONDS - 1))
        assertFalse(AnnouncementRules.isFresh(0, AnnouncementRules.FRESH_SECONDS))
    }

    @Test
    fun `a longer text stays longer, within limits`() {
        assertTrue(AnnouncementRules.showMs("a") < AnnouncementRules.showMs("a".repeat(100)))
        assertTrue(AnnouncementRules.showMs("") >= AnnouncementRules.MIN_SHOW_MS)
        assertEquals(AnnouncementRules.MAX_SHOW_MS, AnnouncementRules.showMs("a".repeat(100_000)))
    }

    private class Seen(vararg ids: Long) : SeenAnnouncements {
        val ids = ids.toMutableSet()
        override fun has(messageId: Long) = messageId in ids
        override fun add(messageId: Long) { ids.add(messageId) }
    }

    private fun post(id: Long, text: String = "m$id", sticky: Boolean = false) = Announcement(id, id * 10, text, sticky)

    @Test
    fun `messages are shown one at a time, the oldest first, and never twice`() {
        val seen = Seen(1)
        val board = AnnouncementBoard(seen)
        board.said(post(1))
        assertNull("seen before", board.current.value)
        board.said(post(3))
        board.said(post(4))
        board.said(post(2))
        assertEquals(3L, board.current.value?.messageId)
        board.done(3)
        assertEquals(2L, board.current.value?.messageId)
        board.done(2)
        assertEquals(4L, board.current.value?.messageId)
        board.done(4)
        assertNull(board.current.value)
        // The channel is looked at again every now and then: the same posts come back.
        (1L..4L).forEach { board.said(post(it)) }
        assertNull(board.current.value)
        assertEquals(setOf(1L, 2L, 3L, 4L), seen.ids)
    }

    @Test
    fun `an edit changes the message on the screen, and one that was closed stays closed`() {
        val board = AnnouncementBoard(Seen())
        board.said(post(1, "helo"))
        board.said(post(1, "hello"))
        assertEquals("hello", board.current.value?.text)
        board.done(1)
        board.said(post(1, "hello again"))
        assertNull(board.current.value)
    }

    @Test
    fun `a deleted post leaves the screen, and what waited behind it comes`() {
        val seen = Seen()
        val board = AnnouncementBoard(seen)
        board.said(post(1))
        board.said(post(2))
        board.said(post(3))
        board.gone(setOf(1, 2))
        assertEquals(3L, board.current.value?.messageId)
        board.gone(setOf(3))
        assertNull(board.current.value)
        assertTrue("nothing deleted counts as shown", seen.ids.isEmpty())
    }

    @Test
    fun `a television that was off for a day is not flooded`() {
        val seen = Seen()
        val board = AnnouncementBoard(seen)
        board.said(post(1))
        (2L..9L).forEach { board.said(post(it)) }
        val shown = generateSequence { board.current.value?.messageId?.also(board::done) }.toList()
        assertEquals(listOf(1L, 7L, 8L, 9L), shown)
        assertEquals((1L..9L).toSet(), seen.ids)
    }
}
