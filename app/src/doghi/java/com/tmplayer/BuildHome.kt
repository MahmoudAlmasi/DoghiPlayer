package com.tmplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.vector.ImageVector
import com.tmplayer.data.AddedChat
import com.tmplayer.data.AddedChoice
import com.tmplayer.data.AddedMode
import com.tmplayer.data.MediaItem
import com.tmplayer.data.ResumeRecord
import com.tmplayer.data.SettingsStore
import com.tmplayer.data.WatchedRecord
import com.tmplayer.doghi.CatalogPlace
import com.tmplayer.doghi.CatalogScreen
import com.tmplayer.doghi.CatalogWords
import com.tmplayer.ui.i18n.LocalStrings
import com.tmplayer.ui.icons.TmIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * The DoghiPlayer build's Home (-PtmBrand=doghi): the films of one channel, @somi2009, from their own
 * catalog, in place of the chat browser. No other chat is listed anywhere in the app.
 */
object BuildHome {
    /** Whether this build has a Home of its own. */
    val present: Boolean get() = true

    /** @somi2009, the one chat this build shows. */
    const val CHANNEL_ID = -1005837574828L
    private val choice = AddedChoice(AddedMode.Picked, listOf(AddedChat(CHANNEL_ID, "somi2009")))

    /** Where the bar was pressed to go, for the catalog to follow. */
    internal val asked = MutableStateFlow<CatalogPlace?>(null)

    fun goHome() { asked.value = CatalogPlace.Home }

    fun goSecond() { asked.value = CatalogPlace.MyList }

    fun goSearch() { asked.value = CatalogPlace.Search }

    /** The bar's second place, which is Chats in the other builds: My list. */
    @Composable
    fun secondPlace(): Pair<String, ImageVector>? = CatalogWords.of(LocalStrings.current.tag).myList to TmIcons.Bookmark

    /** Keeps the app's chat choice on the one channel and skips the questions about chats. */
    @Composable
    fun Rules(settings: SettingsStore) {
        LaunchedEffect(settings) {
            settings.addedChats.collectLatest { stored -> if (stored.ids != choice.ids) settings.setAddedChoice(choice) }
        }
        LaunchedEffect(settings) {
            settings.setupPending.collectLatest { pending -> if (pending) settings.markSetupDone() }
        }
        // The app's tour is about chats, which this build does not show.
        LaunchedEffect(settings) {
            settings.tourState.collectLatest { state -> if (SettingsStore.tipsDue(state)) settings.markTourSkipped() }
        }
    }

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
    ) = CatalogScreen(
        settings = settings,
        continueWatching = continueWatching.filter { it.chatId == CHANNEL_ID },
        watched = watched.filter { it.chatId == CHANNEL_ID },
        onPlay = onPlay,
        onResume = onResume,
        onOpenSettings = onOpenSettings,
        onOpenDownloads = onOpenDownloads,
        onMessage = onMessage,
    )
}
