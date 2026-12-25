package com.doghiplayer.data

import com.doghiplayer.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A message to everybody who has DoghiPlayer open, from its owner, who writes it on a page of his own
 * (message/worker.js, docs/messages.md).
 */
data class Announcement(
    /** The time it was sent, so a later one has a higher number. */
    val messageId: Long,
    val text: String,
    /** Stays until OK is pressed; the others leave by themselves. */
    val sticky: Boolean,
)

/** What the page's answer has to look like, and what a screen can carry. The web player has the same (`announceFeed.ts`). */
object AnnouncementRules {
    /** A screen across the room is not for reading an article. */
    const val MAX_CHARS = 400
    const val MAX_LINES = 8

    const val MIN_SHOW_MS = 12_000L
    const val MAX_SHOW_MS = 45_000L
    private const val READ_MS_PER_CHAR = 130L

    /** The messages in an answer of `/now`, or null for one that is none: an error's page, half an answer. */
    fun read(body: String): List<Announcement>? {
        val messages = try {
            JSONObject(body).optJSONArray("messages")
        } catch (_: Exception) {
            null
        } ?: return null
        return (0 until messages.length()).mapNotNull { at ->
            val one = messages.opt(at) as? JSONObject ?: return@mapNotNull null
            of(one.optLong("id"), one.opt("text") as? String, one.opt("sticky") == true)
        }
    }

    /** One message, or null when there is nothing in it to show. */
    fun of(messageId: Long, text: String?, sticky: Boolean): Announcement? {
        val tidied = tidy(text.orEmpty())
        return if (messageId <= 0 || tidied.isEmpty()) null else Announcement(messageId, tidied, sticky)
    }

    private fun tidy(text: String): String {
        val lines = ArrayList<String>()
        for (raw in text.lineSequence()) {
            val line = raw.filterNot { it.isISOControl() }.trim()
            // One blank line between two paragraphs, none at the ends.
            if (line.isEmpty() && (lines.isEmpty() || lines.last().isEmpty())) continue
            lines.add(line)
        }
        while (lines.lastOrNull()?.isEmpty() == true) lines.removeAt(lines.lastIndex)
        val kept = lines.take(MAX_LINES).joinToString("\n")
        if (kept.length <= MAX_CHARS) return if (lines.size > MAX_LINES) kept.trimEnd() + "…" else kept
        // Never through the middle of an emoji.
        val end = if (kept[MAX_CHARS - 1].isHighSurrogate()) MAX_CHARS - 1 else MAX_CHARS
        return kept.substring(0, end).trimEnd() + "…"
    }

    /** How long a message that leaves by itself stays: long enough to notice it and read it twice. */
    fun showMs(text: String): Long = (MIN_SHOW_MS + text.length * READ_MS_PER_CHAR).coerceAtMost(MAX_SHOW_MS)
}

/** Which messages this device has shown, so none comes twice. */
interface SeenAnnouncements {
    fun has(messageId: Long): Boolean
    fun add(messageId: Long)
}

/**
 * The messages waiting to be shown and the one on the screen, apart from any screen. One at a time,
 * the oldest first; a television that was off for a day gets the newest [MOST] and no more.
 */
class AnnouncementBoard(private val seen: SeenAnnouncements) {
    private val waiting = ArrayList<Announcement>()
    private val _current = MutableStateFlow<Announcement?>(null)

    /** What belongs on the screen now. */
    val current: StateFlow<Announcement?> = _current.asStateFlow()

    /** All there is now: what is no longer among [messages] was removed, and leaves the screen at once. */
    fun are(messages: List<Announcement>) {
        val ids = messages.mapTo(HashSet()) { it.messageId }
        gone((waiting + listOfNotNull(_current.value)).map { it.messageId }.filterNot { it in ids }.toSet())
        messages.forEach(::said)
    }

    /** A message was sent. */
    fun said(message: Announcement) {
        if (_current.value?.messageId == message.messageId) {
            _current.value = message
            return
        }
        waiting.removeAll { it.messageId == message.messageId }
        if (seen.has(message.messageId)) return
        waiting.add(message)
        waiting.sortWith(compareBy(Announcement::messageId))
        while (waiting.size > MOST) seen.add(waiting.removeAt(0).messageId)
        next()
    }

    /** Removed by its owner: off the screen at once. */
    fun gone(messageIds: Set<Long>) {
        waiting.removeAll { it.messageId in messageIds }
        if (_current.value?.messageId in messageIds) _current.value = null
        next()
    }

    /** It was shown long enough, or OK was pressed. */
    fun done(messageId: Long) {
        seen.add(messageId)
        if (_current.value?.messageId == messageId) _current.value = null
        next()
    }

    private fun next() {
        if (_current.value == null) _current.value = waiting.removeFirstOrNull()
    }

    private companion object {
        const val MOST = 3
    }
}
