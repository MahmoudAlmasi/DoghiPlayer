package com.doghiplayer.player

import com.doghiplayer.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which files of a video have the Persian dub, and which are offered beside the one playing. */
class OtherVoicesTest {

    private fun file(message: Long, name: String, height: Int = 0, caption: String = "") = MediaItem(
        chatId = -100L, messageId = message, fileId = message.toInt(), title = name, sizeBytes = 1, durationSec = 1, mimeType = "video/x-matroska",
        thumbnailFileId = 0, miniThumbnail = null, date = 0, fileName = name, caption = caption, width = height * 16 / 9, height = height,
    )

    @Test
    fun `a dubbed file is known by its name`() {
        for (name in listOf("Some.Video.2024.1080p.Dubbed.mkv", "Some Video 2024 DUBLE.mkv", "ویدئو دوبله فارسی.mkv", "Some.Video.Farsi.Dub.mkv")) assertTrue(name, OtherVoices.named(name))
        for (name in listOf("Some.Video.2024.1080p.mkv", "Dublin.2024.mkv", "Some.Video.SoftSub.mkv", "Some.Video.No.Dub.mkv", "", "...")) assertFalse(name, OtherVoices.named(name))
    }

    @Test
    fun `a caption counts only where the name says nothing and it names one of the two`() {
        assertTrue(OtherVoices.named("video.mkv", "دوبله فارسی 720p"))
        assertFalse(OtherVoices.named("video.SoftSub.mkv", "دوبله فارسی"))
        assertFalse(OtherVoices.named("video.mkv", "دوبله و زیرنویس فارسی"))
        assertFalse(OtherVoices.named("video.mkv", "بدون دوبله"))
    }

    @Test
    fun `only the files in the other voice are offered, the nearest picture first`() {
        val here = file(1, "Some.Video.2024.1080p.mkv", 1080)
        val same = file(2, "Some.Video.2024.720p.mkv", 720)
        val low = file(3, "Some.Video.2024.480p.Dubbed.mkv", 480)
        val high = file(4, "Some.Video.2024.1080p.Dubbed.mkv", 1080)
        val offered = OtherVoices.of(here, listOf(here, same, low, high))
        assertEquals(listOf(4L, 3L), offered.map { it.copy.messageId })
        assertTrue(offered.all { it.persian })
        assertEquals(listOf(1L, 2L), OtherVoices.of(high, listOf(here, same, low, high)).map { it.copy.messageId })
        assertTrue(OtherVoices.of(here, listOf(here)).isEmpty())
        assertTrue(OtherVoices.of(here, emptyList()).isEmpty())
    }

    @Test
    fun `what the catalog said goes before the name`() {
        val plain = file(91, "Another.Video.2024.mkv")
        val other = file(92, "Another.Video.2024.720p.mkv")
        OtherVoices.note(other, persian = true)
        assertEquals(listOf(92L), OtherVoices.of(plain, listOf(plain, other)).map { it.copy.messageId })
    }
}
