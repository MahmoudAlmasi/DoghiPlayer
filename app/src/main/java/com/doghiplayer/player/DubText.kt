package com.doghiplayer.player

import kotlin.math.pow

/** What is read aloud of a subtitle, and when: the pure half of [SubtitleDub]. */
object DubText {
    private val TAGS = Regex("""\{[^}]*\}|<[^>]*>""")
    private val ASIDES = Regex("""\[[^\]]*\]|\([^)]*\)|[♪♫#*_~]+""")
    private val CREDIT = Regex("""https?:|www\.|@\w|\.(?:com|ir|net|org|tv)\b|زیر[\s\u200c]*نویس|مترجم|ترجمه[\s\u200c]*(?:از|:)|هماهنگ""", RegexOption.IGNORE_CASE)
    private val SPACE = Regex("""\s+""")

    /** Letters Persian is written with and Arabic is not. */
    private const val PERSIAN = "پچژگکی"

    fun isPersian(text: String): Boolean = text.any { it in PERSIAN }

    /**
     * Whether [file] is Persian, by the letters Arabic does not have. A fifth of its lines is enough:
     * many Persian files are typed with the Arabic ye and kaf, and then only four letters tell.
     */
    fun isPersian(file: SecondSubtitle): Boolean {
        val some = file.lines.take(400)
        return some.isNotEmpty() && some.count { isPersian(it.text) } * 5 > some.size
    }

    /** The words of [text] to say: no sounds in brackets, songs' notes, formatting or credits. Empty when nothing is left. */
    fun spoken(text: String): String {
        val lines = text.replace(TAGS, "").lines().filterNot { CREDIT.containsMatchIn(it) }
        val said = lines.joinToString(" ") { it.trim().trimStart('-', '\u2013', '\u2014', ' ') }
            .replace(ASIDES, " ").replace('ي', 'ی').replace('ك', 'ک').replace(SPACE, " ").trim().take(MOST)
        return if (said.any { it.isLetterOrDigit() }) said else ""
    }

    /** How long line [index] may take: until the next one starts, but never less than its own time on screen. */
    fun roomMs(lines: List<SecondSubtitle.Line>, index: Int): Long {
        val line = lines[index]
        val next = lines.getOrNull(index + 1)?.startUs ?: (line.endUs + 1_000_000)
        return maxOf(line.endUs, minOf(next, line.endUs + 1_500_000)).minus(line.startUs).coerceAtLeast(300_000) / 1000
    }

    /**
     * The speed to ask the voice for so that [text] fits [roomMs]. The voice says [CHARS] letters a
     * second at 1 and gains less than it is asked for, hence the power (measured: 1.8 gives 1.65).
     */
    fun speed(text: String, roomMs: Long): Float {
        val needed = text.length / CHARS / (roomMs / 1000.0)
        return if (needed <= 1.0) 1f else needed.pow(1.2).toFloat().coerceIn(1f, 1.9f)
    }

    /** Which voice answers a film voice of [pitchHz]: 0 the man's, 1 the woman's, the [last] one where it is not plain. */
    fun voiceFor(pitchHz: Int, last: Int): Int = when {
        pitchHz <= 0 -> last
        pitchHz < 155 -> 0
        pitchHz > 175 -> 1
        else -> last
    }

    /** The line to say at [atMs]: the first after [last] begun and not yet too late, or -1. */
    fun due(lines: List<SecondSubtitle.Line>, atMs: Long, last: Int): Int {
        val at = atMs * 1000
        for (index in (last + 1).coerceAtLeast(0) until lines.size) {
            val line = lines[index]
            if (line.startUs > at) return -1
            if (at < line.startUs + LATE_US) return index
        }
        return -1
    }

    /** The next line to make ready: not yet [ready], starting between just now and [AHEAD_MS] from now, or -1. */
    fun toMake(lines: List<SecondSubtitle.Line>, atMs: Long, ready: Set<Int>): Int =
        lines.indices.firstOrNull { index ->
            val start = lines[index].startUs / 1000
            start > atMs - 500 && start < atMs + AHEAD_MS && index !in ready
        } ?: -1

    const val AHEAD_MS = 60_000L
    private const val LATE_US = 1_800_000L
    private const val MOST = 300
    private const val CHARS = 11.8
}
