package com.doghiplayer.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A message to everybody who has DoghiPlayer open, from whoever runs its channel (docs/messages.md):
 * an ordinary post there that starts with [AnnouncementRules.TAGS], such as "#doghi Back at 9 tonight".
 * Nothing but the channel carries it, so nobody else can send one and no server is needed.
 */
data class Announcement(
    val messageId: Long,
    /** When it was posted, in seconds since 1970, as Telegram says it. */
    val date: Long,
    val text: String,
    /** Stays until OK is pressed; the others leave by themselves. */
    val sticky: Boolean,
)

/** What a post has to look like, and how long it is news. The web player has the same (`announcements.ts`). */
object AnnouncementRules {
    /** "#doghi", and the same said in Persian. */
    val TAGS: List<String> = listOf("#doghi", "#دوقی")

    /** A television switched on later than this after the post no longer shows it. */
    const val FRESH_SECONDS = 48L * 3600

    /** A screen across the room is not for reading an article. */
    const val MAX_CHARS = 400
    const val MAX_LINES = 8

    const val MIN_SHOW_MS = 12_000L
    const val MAX_SHOW_MS = 45_000L
    private const val READ_MS_PER_CHAR = 130L

    /** What keyboards and messengers slip in before the first letter of a line, right to left ones above all. */
    private fun Char.isMark(): Boolean =
        this in '\u200B'..'\u200F' || this in '\u202A'..'\u202E' || this in '\u2066'..'\u2069' || this == '\uFEFF'

    /** The message in a channel's post, or null for every other post. */
    fun of(messageId: Long, date: Long, post: String?): Announcement? {
        val start = post.orEmpty().trimStart { it.isWhitespace() || it.isMark() }
        val tag = TAGS.firstOrNull { start.startsWith(it, ignoreCase = true) } ?: return null
        var rest = start.substring(tag.length)
        // "#doghiplayer" is another hashtag.
        if (rest.firstOrNull()?.let { it.isLetterOrDigit() || it == '_' } == true) return null
        rest = rest.trimStart { it.isWhitespace() || it.isMark() }
        val sticky = rest.startsWith('!')
        val text = tidy(rest.trimStart('!').trimStart { it.isWhitespace() || it.isMark() || it == ':' })
        return if (text.isEmpty()) null else Announcement(messageId, date, text, sticky)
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

    /** Whether a post of [date] is still news at [now], both in seconds. A clock a little behind Telegram's is forgiven. */
    fun isFresh(date: Long, now: Long): Boolean = now - date < FRESH_SECONDS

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

    /** A message was posted, or its post was edited: what it says now. */
    fun said(message: Announcement) {
        if (_current.value?.messageId == message.messageId) {
            _current.value = message
            return
        }
        waiting.removeAll { it.messageId == message.messageId }
        if (seen.has(message.messageId)) return
        waiting.add(message)
        waiting.sortWith(compareBy<Announcement>({ it.date }, { it.messageId }))
        while (waiting.size > MOST) seen.add(waiting.removeAt(0).messageId)
        next()
    }

    /** Posts deleted, or edited into something that is no message: off the screen at once. */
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
