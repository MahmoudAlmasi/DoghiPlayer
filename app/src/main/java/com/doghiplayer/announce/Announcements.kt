package com.doghiplayer.announce

import android.app.Application
import android.content.Context
import com.doghiplayer.App
import com.doghiplayer.data.AnnouncementBoard
import com.doghiplayer.data.AnnouncementFeed
import com.doghiplayer.data.SeenAnnouncements
import com.doghiplayer.platform.JobFailures
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * Messages from whoever runs the channel to the people who have the app open (docs/messages.md): heard
 * by [AnnouncementFeed], kept in order by [AnnouncementBoard], drawn over every screen, the player's
 * included, by [AnnouncementOverlay].
 */
object Announcements {
    private const val AFTER_A_FAILURE_MS = 5 * 60_000L

    /** What is on the screen and what waits, once [start] was called. The main thread's. */
    var board: AnnouncementBoard? = null
        private set

    /** Follows the channel [chatId], known in public as [username]. Once, from the main thread. */
    fun start(app: Application, chatId: Long, username: String) {
        if (board != null) return
        val board = AnnouncementBoard(SeenOnDevice(app)).also { board = it }
        AnnouncementOverlay(board).attach(app)
        val feed = AnnouncementFeed(chatId, username, inFront = { App.inFront })
        // The board is the main thread's alone: the overlay reads and answers it there.
        App.backgroundScope.launch(Dispatchers.Main) {
            while (true) {
                try {
                    feed.changes().flowOn(Dispatchers.Default).collect { change ->
                        when (change) {
                            is AnnouncementFeed.Change.Said -> board.said(change.message)
                            is AnnouncementFeed.Change.Gone -> board.gone(change.messageIds)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    JobFailures.handle("messages from the channel", e)
                }
                delay(AFTER_A_FAILURE_MS)
            }
        }
    }
}

/** The posts this device has shown, the newest [KEPT] of them. */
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
