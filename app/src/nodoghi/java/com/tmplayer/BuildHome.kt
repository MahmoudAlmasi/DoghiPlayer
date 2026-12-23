package com.tmplayer

import androidx.compose.runtime.Composable
import com.tmplayer.data.MediaItem
import com.tmplayer.data.ResumeRecord
import com.tmplayer.data.SettingsStore

/** Every build but DoghiPlayer's: Home is the app's own browser, and nothing here draws. */
object BuildHome {
    val present: Boolean get() = false

    @Composable
    fun Rules(settings: SettingsStore) = Unit

    @Composable
    fun Screen(
        settings: SettingsStore,
        continueWatching: List<ResumeRecord>,
        onPlay: (MediaItem, String) -> Unit,
        onResume: (ResumeRecord) -> Unit,
        onOpenSettings: () -> Unit,
        onOpenDownloads: () -> Unit,
        onMessage: (String) -> Unit,
    ) = Unit
}
