package com.doghiplayer.announce

import android.app.Application
import android.content.Context
import android.os.SystemClock
import com.doghiplayer.App
import com.doghiplayer.data.AnnouncementBoard
import com.doghiplayer.data.AnnouncementFeed
import com.doghiplayer.data.SeenAnnouncements
import com.doghiplayer.platform.JobFailures
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Messages from DoghiPlayer's owner to the people who have the app open (docs/messages.md): asked for by
 * [AnnouncementFeed], kept in order by [AnnouncementBoard], drawn over every screen, the player's
 * included, by [AnnouncementOverlay].
 */
object Announcements {
    /** How often a screen somebody is looking at asks; one that comes back to the front asks at once. */
    private const val ASK_EVERY_MS = 2 * 60_000L
    private const val LOOK_EVERY_MS = 5_000L

    /** What is on the screen and what waits, once [start] was called. The main thread's. */
    var board: AnnouncementBoard? = null
        private set

    /** Once, from the main thread. */
    fun start(app: Application, feed: AnnouncementFeed = AnnouncementFeed()) {
        if (board != null) return
        val board = AnnouncementBoard(SeenOnDevice(app)).also { board = it }
        AnnouncementOverlay(board).attach(app)
        // The board is the main thread's alone: the overlay reads and answers it there.
        App.backgroundScope.launch(Dispatchers.Main) {
            var asked: Long? = null
            while (true) {
                val now = SystemClock.elapsedRealtime()
                if (App.inFront && asked.let { it == null || now - it >= ASK_EVERY_MS }) {
                    asked = now
                    try {
                        withContext(Dispatchers.IO) { feed.now() }?.let(board::are)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        JobFailures.handle("messages to the television", e)
                    }
                }
                delay(LOOK_EVERY_MS)
            }
        }
    }
}

/** The messages this device has shown, the newest [KEPT] of them. */
internal class SeenOnDevice(context: Context) : SeenAnnouncements {
    private val prefs = context.getSharedPreferences("doghi_messages", Context.MODE_PRIVATE)
    private val ids: LinkedHashSet<Long> =
        prefs.getString(IDS, null).orEmpty().split(',').mapNotNull(String::toLongOrNull).toCollection(LinkedHashSet())

    override fun has(messageId: Long): Boolean = messageId in ids

    override fun add(messageId: Long) {
        if (!ids.add(messageId)) return
        while (ids.size > KEPT) ids.remove(ids.first())
        prefs.edit().putString(IDS, ids.joinToString(",")).apply()
    }

    private companion object {
        const val IDS = "shown"
        const val KEPT = 100
    }
}

/** The few words around a message, in the languages of the catalog's own; anything else reads English. */
internal class AnnouncementWords(val title: String, val ok: String) {
    companion object {
        fun of(tag: String): AnnouncementWords = when (tag.substringBefore('-').lowercase()) {
            "fa" -> AnnouncementWords(title = "پیام دوقی پلیر", ok = "باشه")
            "de" -> AnnouncementWords(title = "Nachricht von DoghiPlayer", ok = "OK")
            else -> AnnouncementWords(title = "A message from DoghiPlayer", ok = "OK")
        }
    }
}
