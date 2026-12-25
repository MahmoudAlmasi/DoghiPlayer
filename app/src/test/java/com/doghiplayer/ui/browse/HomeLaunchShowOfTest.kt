package com.doghiplayer.ui.browse

import com.doghiplayer.data.HomeRow
import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.SeriesShelf
import com.doghiplayer.data.ShelfEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** A lone episode on the hero finds its show among Home's rows, so Details can open the Series page. */
class HomeLaunchShowOfTest {
    private var nextId = 1L

    private fun video(name: String, chatId: Long = 7): MediaItem = nextId++.let { id ->
        MediaItem(
            chatId = chatId, messageId = id, fileId = id.toInt(), title = name, sizeBytes = 900_000_000,
            durationSec = 2_400, mimeType = "video/x-matroska", thumbnailFileId = 0, miniThumbnail = null,
            date = (1000 - id).toInt(), fileName = name,
        )
    }

    @Test
    fun `an episode of a show on Home finds that show, a stranger or another chat does not`() {
        val a = video("Harbour.Lights.S02E05.720p.mkv")
        val b = video("Harbour.Lights.S02E06.720p.mkv")
        val shows = SeriesShelf.arrange(listOf(a, b)).filterIsInstance<ShelfEntry.Show>()
        val rows = listOf(HomeRow.Recent(entries = shows, loaded = true))
        assertNotNull(HomeLaunch.showOf(a, rows))
        assertEquals(shows.single().series.key, HomeLaunch.showOf(b, rows)?.key)
        assertNull(HomeLaunch.showOf(video("Other.Show.S01E01.720p.mkv"), rows))
        assertNull(HomeLaunch.showOf(a.copy(chatId = 99), rows))
        assertNull(HomeLaunch.showOf(a, emptyList()))
    }
}
