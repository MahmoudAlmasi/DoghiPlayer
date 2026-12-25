package com.doghiplayer.player

import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.VideoCopies
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** Another file of the video playing, whose sound is in the other voice. */
class OtherVoice(val copy: MediaItem, val persian: Boolean)

/**
 * The Persian dub of a video is often a file of its own beside the one with the original sound.
 * Which is which comes from the catalog where it said ([note]), else from the file's name.
 */
object OtherVoices {
    private val known = ConcurrentHashMap<String, Boolean>()

    fun note(item: MediaItem, persian: Boolean) {
        if (known.size > MAX) known.clear()
        known[item.id] = persian
    }

    fun isPersian(item: MediaItem): Boolean = known[item.id] ?: named(item.fileName.ifBlank { item.title }, item.caption)

    /** The files among [copies] in the voice [here] does not have, the one nearest its picture first. */
    fun of(here: MediaItem, copies: List<MediaItem>): List<OtherVoice> {
        val mine = isPersian(here)
        val height = VideoCopies.heightOf(here) ?: 0
        return copies
            .filter { it.id != here.id && isPersian(it) != mine }
            .sortedBy { abs((VideoCopies.heightOf(it) ?: 0) - height) }
            .take(MOST)
            .map { OtherVoice(it, !mine) }
    }

    /** Whether a file's name, else its caption, says it is dubbed in Persian. */
    fun named(name: String, caption: String = ""): Boolean {
        if (NO_DUB.containsMatchIn(name)) return false
        if (DUB.containsMatchIn(name)) return true
        // A caption that names both is about the post, not about this file.
        return !SUB.containsMatchIn(name) && DUB.containsMatchIn(caption) && !SUB.containsMatchIn(caption) && !NO_DUB.containsMatchIn(caption)
    }

    private const val MAX = 400
    private const val MOST = 3
    private val DUB = Regex("""(?<![a-z])(?:dub|dubbed|duble|dubleh|doble|dobleh)(?![a-z])|دوبله""", RegexOption.IGNORE_CASE)
    private val NO_DUB = Regex("""(?<![a-z])no[ ._-]?dub|بدون[\s\u200c]*دوبله""", RegexOption.IGNORE_CASE)
    private val SUB = Regex("""(?<![a-z])(?:soft|hard|fa|farsi|persian)?[ ._-]?sub(?:bed|title|titles|s)?(?![a-z])|زیر[\s\u200c]*نویس""", RegexOption.IGNORE_CASE)
}
