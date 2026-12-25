package com.doghiplayer.player

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser

/**
 * A subtitle file shown beside the track the player plays: read once, then asked for its line by
 * the position. The player itself selects one text track at a time, so this one is drawn by us.
 */
class SecondSubtitle(val label: String, lines: List<Line>) {

    class Line(val startUs: Long, val endUs: Long, val text: String)

    val lines: List<Line> = lines.sortedBy { it.startUs }

    /** When its last line ends. */
    val endMs: Long get() = (lines.maxOfOrNull { it.endUs } ?: 0L) / 1000

    /** Written from right to left (Persian, Arabic, Hebrew): most of its first lines are. */
    val rightToLeft: Boolean = this.lines.take(SAMPLE).let { some ->
        some.isNotEmpty() && some.count { line -> line.text.any(::isRightToLeft) } * 2 > some.size
    }

    /** What it says at [positionMs], or null in a pause. */
    fun textAt(positionMs: Long): String? {
        val at = positionMs * 1000
        val said = ArrayList<String>(2)
        for (line in lines) {
            if (line.startUs > at) break
            if (at < line.endUs) said += line.text
        }
        return said.distinct().joinToString("\n").ifBlank { null }
    }

    companion object {
        private const val SAMPLE = 60

        /** How long a line without an end of its own stays, when nothing follows it sooner. */
        private const val OPEN_END_US = 5_000_000L

        private fun isRightToLeft(c: Char): Boolean = when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
            else -> false
        }

        /** Reads [bytes] of [mimeType]; null for a file with no line that can be shown. */
        @OptIn(UnstableApi::class)
        fun read(label: String, bytes: ByteArray, mimeType: String): SecondSubtitle? = runCatching {
            val format = Format.Builder().setSampleMimeType(mimeType).build()
            // A file kept in an old code page (Windows Arabic) is read as the player reads one.
            val factory = SubtitleEncoding(DefaultSubtitleParserFactory())
            if (!factory.supportsFormat(format)) return@runCatching null
            class Raw(val start: Long, val end: Long, val text: String)
            val raw = ArrayList<Raw>()
            factory.create(format).parse(bytes, SubtitleParser.OutputOptions.allCues()) { cues ->
                val text = cues.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
                if (cues.startTimeUs != C.TIME_UNSET) raw += Raw(cues.startTimeUs, cues.endTimeUs, text)
            }
            raw.sortBy { it.start }
            // An empty entry only ends the one before it.
            val lines = raw.mapIndexedNotNull { index, line ->
                if (line.text.isEmpty()) return@mapIndexedNotNull null
                val end = if (line.end != C.TIME_UNSET) line.end
                else raw.drop(index + 1).firstOrNull { it.start > line.start }?.start?.coerceAtMost(line.start + OPEN_END_US) ?: (line.start + OPEN_END_US)
                Line(line.start, end, line.text).takeIf { it.endUs > it.startUs }
            }
            if (lines.isEmpty()) null else SecondSubtitle(label, lines)
        }.getOrNull()
    }
}

/** Two subtitles as one block of text: the upper one smaller, so the eye goes to the lower one first. */
object TwoSubtitles {
    const val UPPER_SIZE = 0.75f

    /**
     * [main] with [second] added. One block draws both, so they never lie over each other however
     * many lines either has, and the viewer's size, colour, position and box hold for the two. Where
     * [main] is a picture or stands somewhere of its own, [second] goes to the top of the picture.
     */
    @OptIn(UnstableApi::class)
    fun over(main: List<Cue>, second: String?, secondBelow: Boolean): List<Cue> {
        if (second.isNullOrBlank()) return main
        if (main.isEmpty()) return listOf(Cue.Builder().setText(if (secondBelow) second else small(second)).build())
        if (!main.all(::atTheFoot)) {
            return main + Cue.Builder().setText(small(second))
                .setLine(TOP, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_START).build()
        }
        val own = SpannableStringBuilder()
        main.forEach { cue ->
            if (own.isNotEmpty()) own.append('\n')
            own.append(cue.text)
        }
        val (upper, lower) = if (secondBelow) own to second else second to own
        val both = SpannableStringBuilder(small(upper)).append('\n').append(lower)
        return listOf(main.first().buildUpon().setText(both).build())
    }

    private const val TOP = 0.05f

    /** Text in its usual place at the foot of the picture, which is where a second one can join it. */
    @OptIn(UnstableApi::class)
    private fun atTheFoot(cue: Cue): Boolean {
        if (cue.bitmap != null || cue.text.isNullOrEmpty() || cue.verticalType != Cue.TYPE_UNSET) return false
        return when {
            cue.line == Cue.DIMEN_UNSET -> true
            cue.lineType == Cue.LINE_TYPE_FRACTION -> cue.line >= 0.5f
            else -> cue.line < 0f
        }
    }

    private fun small(text: CharSequence): CharSequence = SpannableStringBuilder(text).apply {
        setSpan(RelativeSizeSpan(UPPER_SIZE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
