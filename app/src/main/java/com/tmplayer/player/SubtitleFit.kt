package com.tmplayer.player

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * When someone speaks in the video, as far as it has been heard: a likelihood from 0 to 100 for
 * each [BIN_MS] of it, and the pitch of the voice there. Written by the listener's thread, read by any.
 */
class SpeechTimeline(lengthMs: Long) {
    private val size = (lengthMs.coerceIn(60_000, LONGEST_MS) / BIN_MS).toInt() + 1
    private val speech = ByteArray(size) { UNHEARD }
    private val pitch = ShortArray(size)

    @Volatile
    var heardBins = 0
        private set

    fun put(atMs: Long, likelihood: Float, pitchHz: Int = 0) {
        val bin = (atMs / BIN_MS).toInt()
        if (atMs < 0 || bin >= size) return
        val value = (likelihood.coerceIn(0f, 1f) * 100).toInt().toByte()
        val was = speech[bin]
        if (was == UNHEARD) heardBins++
        if (value > was) speech[bin] = value
        if (pitchHz > 0) pitch[bin] = pitchHz.toShort()
    }

    fun at(bin: Int): Int = if (bin in 0 until size) speech[bin].toInt() else UNHEARD.toInt()

    /** The middle pitch of the voices heard between the two moments, or 0 when too little was. */
    fun pitch(fromMs: Long, toMs: Long): Int {
        val some = ((fromMs / BIN_MS).toInt().coerceAtLeast(0)..(toMs / BIN_MS).toInt().coerceAtMost(size - 1))
            .map { pitch[it].toInt() }.filter { it > 0 }.sorted()
        return if (some.size < 4) 0 else some[some.size / 2]
    }

    val bins: Int get() = size

    companion object {
        const val BIN_MS = 40
        private const val LONGEST_MS = 6 * 3_600_000L
        private const val UNHEARD: Byte = -1
    }
}

/**
 * Lays a subtitle over the speech heard in the video, the way ffsubsync does it for files
 * (github.com/smacke/ffsubsync): of every shift within a minute, and the speeds a film is resold
 * at, the one where the lines and the voices agree best. It is taken only when it agrees well, and
 * clearly better than any other, so a subtitle of another film is refused rather than forced.
 */
object SubtitleFit {
    /** The video's time is the subtitle's times [rate] plus [shiftMs]. */
    data class Place(val shiftMs: Long, val rate: Double = 1.0) {
        fun toSubtitle(videoMs: Long): Long = ((videoMs - shiftMs) / rate).toLong()

        fun toVideo(subtitleMs: Long): Long = (subtitleMs * rate).toLong() + shiftMs
    }

    /** [agrees] is the correlation, 1 at best; [lead] how far the next best place is behind. */
    data class Found(val place: Place, val agrees: Float, val lead: Float, val lines: Int, val heardMs: Long) {
        val sure: Boolean
            get() = when {
                lines < 10 || heardMs < 60_000 -> false
                heardMs < 110_000 -> agrees >= 0.60f && lead >= 0.25f
                heardMs < 170_000 -> agrees >= 0.50f && lead >= 0.18f
                else -> agrees >= 0.40f && lead >= 0.12f
            }
    }

    /** As it is, and the speeds between cinema's 23.976, 24 and television's 25 pictures a second. */
    val RATES = doubleArrayOf(1.0, 25 / 23.976, 23.976 / 25, 25.0 / 24, 24.0 / 25)

    private const val STEP = 5
    private const val MOST_MS = 60_000
    private const val BIN = SpeechTimeline.BIN_MS

    /** The best place for [lines] over what was heard between [fromMs] and [toMs], or null when nothing was. */
    fun find(heard: SpeechTimeline, lines: List<SecondSubtitle.Line>, fromMs: Long, toMs: Long): Found? {
        val first = (fromMs / BIN).toInt().coerceAtLeast(0)
        val last = (toMs / BIN).toInt().coerceAtMost(heard.bins - 1)
        if (last <= first || lines.isEmpty()) return null
        val fine = Heard(IntArray(last - first + 1) { heard.at(first + it) }, first)
        if (fine.known.size < 500) return null
        val coarse = fine.coarser()
        var best: Triple<Double, Float, Float>? = null
        var shift = 0
        for (rate in RATES) {
            val said = said(lines, rate, first / STEP, coarse.count, BIN * STEP)
            val scores = FloatArray(2 * MOST_MS / (BIN * STEP) + 1) { coarse.score(said, it - MOST_MS / (BIN * STEP)) }
            val top = scores.indices.maxByOrNull { scores[it] } ?: continue
            val next = scores.indices.filter { abs(it - top) * BIN * STEP > 2_000 }.maxOf { scores[it] }
            // Another speed has to be plainly better than the film's own: most subtitles need none.
            val worth = scores[top] - if (rate == 1.0) 0f else 0.05f
            if (best == null || worth > best.second - if (best.first == 1.0) 0f else 0.05f) {
                best = Triple(rate, scores[top], scores[top] - next)
                shift = (top - MOST_MS / (BIN * STEP)) * STEP
            }
        }
        val (rate, _, lead) = best ?: return null
        val said = said(lines, rate, first, fine.count, BIN)
        val near = (shift - 12..shift + 12).maxByOrNull { fine.score(said, it) } ?: shift
        val place = Place(near.toLong() * BIN, rate)
        val covered = lines.count { place.toVideo(it.startUs / 1000) in fromMs..toMs }
        return Found(place, fine.score(said, near), lead, covered, fine.known.size.toLong() * BIN)
    }

    private const val MARGIN = MOST_MS / BIN + 20

    /** Where a line is likely spoken: from its start for as long as saying it takes, which is less than it stays on screen. */
    private fun said(lines: List<SecondSubtitle.Line>, rate: Double, first: Int, count: Int, binMs: Int): BooleanArray {
        val margin = MARGIN * BIN / binMs
        val out = BooleanArray(count + 2 * margin)
        for (line in lines) {
            val start = line.startUs / 1000.0
            val end = minOf(line.endUs / 1000.0, start + line.text.length * 1000.0 / LETTERS_A_SECOND + 350)
            val from = (start * rate / binMs).roundToInt() - first + margin
            val to = (end * rate / binMs).roundToInt() - first + margin
            for (bin in maxOf(from, 0) until minOf(to, out.size)) out[bin] = true
        }
        return out
    }

    private const val LETTERS_A_SECOND = 15

    /** What was heard, as the bins that were ([known]) and how far each is from the mean. */
    private class Heard(private val values: IntArray, private val first: Int) {
        val count = values.size
        val known: IntArray = values.indices.filter { values[it] >= 0 }.toIntArray()
        private val centred: FloatArray
        private val spread: Float

        init {
            val mean = if (known.isEmpty()) 0f else (known.sumOf { values[it] }.toFloat() / known.size)
            centred = FloatArray(known.size) { values[known[it]] - mean }
            spread = sqrt(centred.fold(0.0) { all, value -> all + value * value }).toFloat()
        }

        /** Each [STEP] bins as one, their mean, on the video's own grid. */
        fun coarser(): Heard {
            val from = first / STEP
            val sums = IntArray(count / STEP + 2)
            val counts = IntArray(sums.size)
            for (bin in known) {
                val at = (first + bin) / STEP - from
                sums[at] += values[bin]
                counts[at]++
            }
            return Heard(IntArray(sums.size) { if (counts[it] == 0) -1 else sums[it] / counts[it] }, from)
        }

        /** The correlation of what was heard with [said] moved later by [shift] bins. */
        fun score(said: BooleanArray, shift: Int): Float {
            val margin = (said.size - count) / 2
            var hits = 0
            var sum = 0.0
            for (index in known.indices) {
                val at = known[index] + margin - shift
                if (at in said.indices && said[at]) {
                    hits++
                    sum += centred[index]
                }
            }
            // The mean of [centred] is nothing, so that of the lines falls out of the product.
            val share = hits.toDouble() / known.size
            val lines = sqrt(known.size * share * (1 - share))
            return if (lines <= 0 || spread <= 0f) 0f else (sum / (spread * lines)).toFloat()
        }
    }
}
