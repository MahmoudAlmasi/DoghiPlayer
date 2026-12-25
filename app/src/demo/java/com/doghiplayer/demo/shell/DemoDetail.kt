package com.doghiplayer.demo.shell

import androidx.compose.runtime.Composable
import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.WatchPoint
import com.doghiplayer.ui.browse.MediaDetailOpened

/**
 * The detail panel a long press, a held OK or the info key opens, in the grid's own context (it
 * offers Select videos).
 */
@Composable
fun DemoDetail(
    item: MediaItem,
    chatTitle: String,
    watched: WatchPoint?,
    finished: Boolean,
    onPlay: () -> Unit = {},
    onDownload: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    MediaDetailOpened(
        item = item,
        chatTitle = chatTitle,
        watched = watched,
        finished = finished,
        onPlay = onPlay,
        onSetWatched = {},
        onDownload = onDownload,
        onSelectVideos = {},
        onDismiss = onDismiss,
    )
}
