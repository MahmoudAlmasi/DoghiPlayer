package com.doghiplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.ResumeRecord
import com.doghiplayer.data.SettingsStore
import com.doghiplayer.data.WatchedRecord

/** Every build but DoghiPlayer's: Home is the app's own browser, and nothing here draws. */
object BuildHome {
    val present: Boolean get() = false

    fun goHome() = Unit

    fun goSecond() = Unit

    fun goSearch() = Unit

    /** What was said in the player and only Home can answer. */
    fun hear(heard: List<String>) = Unit

    /** The bar's second place with its icon, or null for Chats. */
    @Composable
    fun secondPlace(): Pair<String, ImageVector>? = null

    @Composable
    fun Rules(settings: SettingsStore) = Unit

    @Composable
    fun Screen(
        settings: SettingsStore,
        continueWatching: List<ResumeRecord>,
        watched: Collection<WatchedRecord>,
        onPlay: (MediaItem, String) -> Unit,
        onResume: (ResumeRecord) -> Unit,
        onOpenSettings: () -> Unit,
        onOpenDownloads: () -> Unit,
        onMessage: (String) -> Unit,
        /** The version on offer, or null, and what opens its window. */
        update: String?,
        onUpdate: () -> Unit,
    ) = Unit
}
