package com.doghiplayer.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a film's video is looked for, with the channel public, private, or named by nothing. */
class ChannelPostTest {

    private fun version(chatId: Long = -1005837574828L, channel: String = "somi2009", messageId: Long = 561L) =
        Version(chatId, channel, messageId, 0L, 0, "1080p", "fa_dub", "")

    @Test
    fun `the channel's id goes before its name`() {
        val links = version().links()
        assertEquals(listOf(5837574828L, null), links.map { it.channelId })
        assertEquals(listOf(null, "somi2009"), links.map { it.username })
        assertTrue(links.all { it.messageId == 561L })
    }

    @Test
    fun `a private channel has only its id`() {
        assertEquals(listOf(5837574828L), version(channel = "").links().map { it.channelId })
    }

    @Test
    fun `a chat that is not a channel falls back to the name`() {
        assertEquals(listOf("somi2009"), version(chatId = 0L).links().map { it.username })
        assertTrue(version(chatId = 0L, channel = "").links().isEmpty())
    }

    @Test
    fun `a number TDLib already multiplied is read back`() {
        assertEquals(561L, version(messageId = 561L * TD_STEP).postNumber())
        assertEquals(561L, version().postNumber())
    }

    @Test
    fun `a private post's null name reads as none`() {
        val json = """{"id":"tmdb:1","title":"A","versions":[{"message_id":7,"chat_id":"-1005837574828","channel_username":null}]}"""
        val read = SomiJson.detail(json).versions.single()
        assertEquals("", read.channel)
        assertEquals(-1005837574828L, read.chatId)
    }

    @Test
    fun `years come once each and only as years`() {
        assertEquals(listOf(2026, 2025), SomiJson.facets("""{"years":[2026,2026,"x",0,-5,2025,null]}""").years)
        assertTrue(SomiJson.facets("""{"years":"garbage"}""").years.isEmpty())
    }

    @Test
    fun `a year is asked for by itself`() {
        val url = SomiJson.browseUrl(MovieFilter(year = 2025, sort = MovieSort.Rating), "de", 1, 20)
        assertTrue(url, url.endsWith("?lang=de&page=1&limit=20&year=2025&sort=rating"))
    }
}
