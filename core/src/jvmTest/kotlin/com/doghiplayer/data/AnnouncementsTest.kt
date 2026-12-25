package com.doghiplayer.data

import com.doghiplayer.online.HttpResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementsTest {

    private fun text(words: String) = AnnouncementRules.of(1, words, false)?.text

    @Test
    fun `the page's answer is read as it is written`() {
        val body = """{"messages":[{"id":1798191784204,"text":"سلام! 😀","sticky":true},{"id":1798191784205,"text":" two\n\n\nlines "}]}"""
        assertEquals(
            listOf(Announcement(1_798_191_784_204, "سلام! 😀", true), Announcement(1_798_191_784_205, "two\n\nlines", false)),
            AnnouncementRules.read(body),
        )
        assertEquals(emptyList<Announcement>(), AnnouncementRules.read("""{"messages":[]}"""))
    }

    @Test
    fun `garbage is no answer, and garbage in an answer is no message`() {
        for (body in listOf("", "null", "[]", "5", "{", "<html>busy</html>", "{}", """{"messages":5}""", """{"error":"x"}""")) {
            assertNull(body, AnnouncementRules.read(body))
        }
        val wild = """{"messages":[null,5,"x",[],{},{"id":1},{"id":2,"text":""},{"id":3,"text":" \n "},{"id":4,"text":9},{"text":"no number"},{"id":-1,"text":"x"},{"id":"seven","text":"x"},{"id":8,"text":"ok","sticky":"yes"}]}"""
        assertEquals(listOf(Announcement(8, "ok", false)), AnnouncementRules.read(wild))
    }

    @Test
    fun `no answer leaves the messages as they are, and says so`() = runBlocking {
        fun feed(answer: () -> HttpResponse) = AnnouncementFeed("https://x.test/now") { answer() }
        assertNull(feed { throw java.io.IOException("offline") }.now())
        assertNull(feed { HttpResponse(503, body = """{"messages":[]}""".encodeToByteArray()) }.now())
        assertEquals(listOf(Announcement(1, "a", false)), feed { HttpResponse(200, body = """{"messages":[{"id":1,"text":"a"}]}""".encodeToByteArray()) }.now())
    }

    @Test
    fun `long and wild texts are cut to what a screen can carry`() {
        val long = text("word ".repeat(1_000))!!
        assertTrue("${long.length}", long.length <= AnnouncementRules.MAX_CHARS + 1)
        assertTrue(long.endsWith("…"))
        val lines = text((1..30).joinToString("\n\n\n") { "line $it" })!!
        assertTrue(lines.lines().size <= AnnouncementRules.MAX_LINES)
        assertFalse("one blank line at most", lines.contains("\n\n\n"))
        assertEquals("a b", text("a\u0000\u0007 b"))
        val emoji = text("x".repeat(AnnouncementRules.MAX_CHARS - 1) + "😀😀")!!
        assertFalse("no half emoji", emoji.dropLast(1).last().isHighSurrogate())
    }

    @Test
    fun `a message the owner removed leaves the screen, and the rest stay`() {
        val board = AnnouncementBoard(Seen())
        board.are(listOf(post(1), post(2)))
        assertEquals(1L, board.current.value?.messageId)
        board.are(listOf(post(2), post(3)))
        assertEquals(2L, board.current.value?.messageId)
        board.are(emptyList())
        assertNull(board.current.value)
        board.are(listOf(post(2)))
        assertEquals("not seen through, so it comes when it is back", 2L, board.current.value?.messageId)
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

    private fun post(id: Long, text: String = "m$id", sticky: Boolean = false) = Announcement(id, text, sticky)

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
        // The page is asked again every now and then: the same messages come back.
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
