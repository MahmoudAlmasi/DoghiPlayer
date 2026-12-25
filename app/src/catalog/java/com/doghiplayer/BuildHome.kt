package com.doghiplayer

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.doghiplayer.announce.Announcements
import com.doghiplayer.data.AddedChat
import com.doghiplayer.data.AddedChoice
import com.doghiplayer.data.AddedMode
import com.doghiplayer.data.DeviceFitRules
import com.doghiplayer.data.DeviceQuirks
import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.ResumeRecord
import com.doghiplayer.data.SettingsStore
import com.doghiplayer.data.Trickplay
import com.doghiplayer.data.WatchedRecord
import com.doghiplayer.catalog.CatalogPlace
import com.doghiplayer.catalog.CatalogScreen
import com.doghiplayer.catalog.CatalogWords
import com.doghiplayer.platform.JobFailures
import com.doghiplayer.ui.i18n.LocalStrings
import com.doghiplayer.ui.icons.DoghiIcons
import com.doghiplayer.ui.onboarding.DeviceProbes
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * DoghiPlayer's Home: the films of one channel, @somi2009, from their own catalog, in front of the chat
 * browser. No other chat is listed anywhere in the app.
 */
object BuildHome {
    /** Whether this build has a Home of its own. */
    val present: Boolean get() = true

    /** @somi2009, the one chat this build shows. */
    const val CHANNEL_ID = -1005837574828L
    private const val CHANNEL = "somi2009"
    private const val FITTED = "fitted"
    private val choice = AddedChoice(AddedMode.Picked, listOf(AddedChat(CHANNEL_ID, CHANNEL)))

    /** Once at start-up: whoever runs the channel can write to the people who have the app open. */
    fun start(app: Application) = Announcements.start(app, CHANNEL_ID, CHANNEL)

    /** Where the bar was pressed to go, for the catalog to follow. */
    internal val asked = MutableStateFlow<CatalogPlace?>(null)

    fun goHome() { asked.value = CatalogPlace.Home }

    fun goSecond() { asked.value = CatalogPlace.MyList }

    fun goSearch() { asked.value = CatalogPlace.Search }

    /** What was said in the player and only the catalog can answer, until it has. */
    internal val heard = MutableStateFlow<List<String>?>(null)

    fun hear(words: List<String>) { heard.value = words }

    /** The bar's second place, which is Chats in the other builds: My list. */
    @Composable
    fun secondPlace(): Pair<String, ImageVector>? = CatalogWords.of(LocalStrings.current.tag).myList to DoghiIcons.Bookmark

    /** Keeps the app's chat choice on the one channel and skips the questions about chats. */
    @Composable
    fun Rules(settings: SettingsStore) {
        LaunchedEffect(settings) {
            settings.addedChats.collectLatest { stored -> if (stored.ids != choice.ids) settings.setAddedChoice(choice) }
        }
        LaunchedEffect(settings) {
            settings.setupPending.collectLatest { pending -> if (pending) settings.markSetupDone() }
        }
        // The setup also fits the app to a weak device; skipped with its questions, it left a slow television with
        // every picture and motion on. What it would have chosen is chosen here, once: each stays its own switch
        // in Settings. A television streams through a small window as well, whatever is free on it today.
        val context = LocalContext.current.applicationContext
        LaunchedEffect(settings) {
            val once = context.getSharedPreferences("doghi_device", Context.MODE_PRIVATE)
            if (once.getBoolean(FITTED, false)) return@LaunchedEffect
            try {
                val probe = withContext(Dispatchers.IO) { DeviceProbes.read(context) }
                val thumbnails = Trickplay.ANDROID_PICTURES_SHOWN && DeviceQuirks.trickplayMemory(context)
                settings.applyRecommendations(DeviceFitRules.recommendations(DeviceFitRules.assess(probe), settings.lightSettings.first(), thumbnails), byDevice = true)
                if (probe.tv && settings.lowStorageModeUnset()) settings.setLowStorageMode(true)
                once.edit().putBoolean(FITTED, true).apply()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Asked again at the next start.
                JobFailures.handle("doghi device fit", e)
            }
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
        /** The version on offer, or null, and what opens its window. */
        update: String?,
        onUpdate: () -> Unit,
    ) = CatalogScreen(
        settings = settings,
        continueWatching = continueWatching.filter { it.chatId == CHANNEL_ID },
        watched = watched.filter { it.chatId == CHANNEL_ID },
        onPlay = onPlay,
        onResume = onResume,
        onOpenSettings = onOpenSettings,
        onOpenDownloads = onOpenDownloads,
        onMessage = onMessage,
        update = update,
        onUpdate = onUpdate,
    )
}
