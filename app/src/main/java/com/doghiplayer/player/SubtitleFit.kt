package com.doghiplayer.player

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
 * Lays a subtitle over the speech heard in the video, on the idea of ffsubsync
 * (github.com/smacke/ffsubsync): of every shift within a minute, and the speeds a film is resold
 * at, the one where the lines and the voices agree best. What changes slower than about ten
 * seconds is taken out of both first, so it is the rhythm of the talk that has to agree and not
 * merely that a scene has talk in it.
 *
 * The numbers here come from four whole films and 35 subtitles of them (src/testDoghi, FilmFitTest).
 */
object SubtitleFit {
    /** The video's time is the subtitle's times [rate] plus [shiftMs]. */
    data class Place(val shiftMs: Long, val rate: Double = 1.0) {
        fun toSubtitle(videoMs: Long): Long = ((videoMs - shiftMs) / rate).toLong()

        fun toVideo(subtitleMs: Long): Long = (subtitleMs * rate).toLong() + shiftMs
    }

    /**
     * [lead] is how far the place is ahead of every other, counted in the spread the others have: a
     * subtitle of another film seldom gets past 2.
     */
    data class Found(val place: Place, val lead: Float, val lines: Int, val heardMs: Long, val speechMs: Long) {
        /** Enough talk to go by, and [least] for the lead. */
        fun sure(least: Float): Boolean = lines >= 12 && speechMs >= 18_000 && lead >= least
    }

    /** As it is, and the speeds between cinema's 23.976, 24 and television's 25 pictures a second. */
    val RATES = doubleArrayOf(1.0, 25 / 23.976, 23.976 / 25, 25.0 / 24, 24.0 / 25)

    private const val BIN = SpeechTimeline.BIN_MS

    /** The bins a first look takes together: a fifth of a second. */
    private const val STEP = 5
    private const val COARSE = BIN * STEP
    private const val MOST = 60_000 / COARSE

    /** Another speed is told from a shift only over a long stretch, and has to be plainly better. */
    private const val RATES_FROM_MS = 290_000L
    private const val RATE_HANDICAP = 1.5f
    private const val LETTERS_A_SECOND = 15
    private const val MARGIN_MS = 70_000

    /** The best place for [lines] over what was heard between [fromMs] and [toMs], or null when that is too little. */
    fun find(heard: SpeechTimeline, lines: List<SecondSubtitle.Line>, fromMs: Long, toMs: Long): Found? {
        val first = (fromMs / BIN).toInt().coerceAtLeast(0) / STEP * STEP
        val last = (toMs / BIN).toInt().coerceAtMost(heard.bins - 1)
        if (last <= first || lines.isEmpty()) return null
        val coarse = coarse(heard, first, last)
        val known = coarse.indices.filter { coarse[it] >= 0 }.toIntArray()
        if (known.size * COARSE < 55_000) return null
        val voice = withoutSlow(FloatArray(coarse.size) { maxOf(coarse[it], 0f) })
        val mean = known.sumOf { voice[it].toDouble() }.toFloat() / known.size
        val values = FloatArray(known.size) { voice[known[it]] - mean }
        val spread = sqrt(values.sumOf { it.toDouble() * it })
        if (spread <= 0.0) return null
        val rates = if (known.size * COARSE >= RATES_FROM_MS) RATES else doubleArrayOf(1.0)
        var bestRate = 1.0
        var bestShift = 0
        var bestLead = Float.NEGATIVE_INFINITY
        for (rate in rates) {
            val said = said(lines, rate, first / STEP, coarse.size, COARSE)
            val (shift, lead) = lead(values, spread, known, withoutSlow(said), margin(COARSE)) ?: continue
            val worth = if (rate == 1.0) lead else lead - RATE_HANDICAP
            if (worth > bestLead) {
                bestLead = worth
                bestRate = rate
                bestShift = shift
            }
        }
        if (bestLead == Float.NEGATIVE_INFINITY) return null
        val place = Place(finer(heard, lines, first, last, bestRate, bestShift * STEP).toLong() * BIN, bestRate)
        val covered = lines.count { place.toVideo(it.startUs / 1000) in fromMs..toMs }
        val speech = known.count { coarse[it] > 50 } * COARSE.toLong()
        return Found(place, bestLead, covered, known.size * COARSE.toLong(), speech)
    }

    /** The shift, in bins, where the two agree best, and how far that is ahead of all more than two seconds from it. */
    private fun lead(values: FloatArray, spread: Double, known: IntArray, said: FloatArray, margin: Int): Pair<Int, Float>? {
        val scores = FloatArray(2 * MOST + 1)
        for (index in scores.indices) {
            val offset = margin - (index - MOST)
            var product = 0.0
            var sum = 0.0
            var squares = 0.0
            for (i in known.indices) {
                val line = said[known[i] + offset]
                product += values[i] * line
                sum += line
                squares += line * line
            }
            val own = squares - sum * sum / known.size
            scores[index] = if (own <= 1e-6) 0f else (product / (spread * sqrt(own))).toFloat()
        }
        val top = scores.indices.maxByOrNull { scores[it] } ?: return null
        val others = scores.indices.filter { abs(it - top) * COARSE > 2_000 }.map { scores[it] }
        val mean = others.average()
        val deviation = sqrt(others.sumOf { (it - mean) * (it - mean) } / others.size)
        if (deviation <= 1e-6) return null
        return top - MOST to ((scores[top] - others.max()) / deviation).toFloat()
    }

    /** The same place to the bin: the best within two fifths of a second of [shift], in bins. */
    private fun finer(heard: SpeechTimeline, lines: List<SecondSubtitle.Line>, first: Int, last: Int, rate: Double, shift: Int): Int {
        val known = (first..last).filter { heard.at(it) >= 0 }.toIntArray()
        val mean = known.sumOf { heard.at(it) }.toFloat() / known.size
        val said = said(lines, rate, first, last - first + 1, BIN)
        val margin = margin(BIN)
        return (shift - 2 * STEP..shift + 2 * STEP).maxByOrNull { at ->
            known.sumOf { bin ->
                val index = bin - first + margin - at
                if (index in said.indices && said[index] > 0f) (heard.at(bin) - mean).toDouble() else 0.0
            }
        } ?: shift
    }

    private fun margin(binMs: Int) = MARGIN_MS / binMs

    /** Each [STEP] bins as their mean, -1 where nothing was heard. */
    private fun coarse(heard: SpeechTimeline, first: Int, last: Int): FloatArray = FloatArray((last - first + 1) / STEP) { index ->
        var sum = 0
        var count = 0
        for (bin in first + index * STEP until first + (index + 1) * STEP) {
            val value = heard.at(bin)
            if (value >= 0) {
                sum += value
                count++
            }
        }
        if (count == 0) -1f else sum.toFloat() / count
    }

    /** [values] less their mean over the ten seconds around each. */
    private fun withoutSlow(values: FloatArray): FloatArray {
        val half = 5_000 / COARSE
        val sums = DoubleArray(values.size + 1)
        for (index in values.indices) sums[index + 1] = sums[index] + values[index]
        return FloatArray(values.size) { index ->
            val from = maxOf(0, index - half)
            val to = minOf(values.size, index + half + 1)
            values[index] - ((sums[to] - sums[from]) / (to - from)).toFloat()
        }
    }

    /** Where a line is likely spoken: from its start for as long as saying it takes, which is less than it stays on screen. */
    private fun said(lines: List<SecondSubtitle.Line>, rate: Double, first: Int, count: Int, binMs: Int): FloatArray {
        val margin = margin(binMs)
        val out = FloatArray(count + 2 * margin)
        for (line in lines) {
            val start = line.startUs / 1000.0
            val end = minOf(line.endUs / 1000.0, start + line.text.length * 1000.0 / LETTERS_A_SECOND + 350)
            val from = (start * rate / binMs - first + margin).coerceIn(0.0, out.size.toDouble()).roundToInt()
            val to = (end * rate / binMs - first + margin).coerceIn(0.0, out.size.toDouble()).roundToInt()
            for (bin in from until to) out[bin] = 1f
        }
        return out
    }
}

/**
 * Follows where a subtitle belongs as the video plays: fed every ten seconds with what was heard.
 * It is placed first when the same place came up three times, or once beyond doubt, and moved the
 * same way; a small move, where a print lost a few pictures at a splice, is followed at once.
 */
class SubtitlePlacer {
    var place: SubtitleFit.Place? = null
        private set
    private var candidate: SubtitleFit.Place? = null
    private var times = 0

    /** Looks at the last two, three, five and ten minutes, the shortest that tells enough. Null when none does. */
    fun look(heard: SpeechTimeline, lines: List<SecondSubtitle.Line>, untilMs: Long): SubtitleFit.Found? {
        var before = 0L
        for (window in WINDOWS_MS) {
            val found = SubtitleFit.find(heard, lines, maxOf(0L, untilMs - window), untilMs) ?: continue
            // Nothing more was heard in the longer stretch than in the last one.
            if (found.heardMs <= before) continue
            before = found.heardMs
            val near = place?.let { moved(it, found.place, untilMs) <= NEAR_MS } == true
            val least = (if (found.heardMs < 170_000) 2.5f else 2.3f) - if (near) 0.5f else 0f
            if (found.sure(least)) return found
        }
        return null
    }

    /** Takes what [look] gave; true when the place is new or has changed. */
    fun take(found: SubtitleFit.Found, atMs: Long): Boolean {
        val now = place
        if (now != null && moved(now, found.place, atMs) <= NEAR_MS) {
            candidate = null
            if (moved(now, found.place, atMs) < WORTH_MS) return false
            place = found.place
            return true
        }
        times = if (candidate?.let { moved(it, found.place, atMs) < SAME_MS } == true) times + 1 else 1
        candidate = found.place
        if (times < 3 && found.lead < BEYOND_DOUBT) return false
        place = found.place
        candidate = null
        return true
    }

    /** Starts over at [at], for another file or a place remembered from before. */
    fun startAt(at: SubtitleFit.Place?) {
        place = at
        candidate = null
        times = 0
    }

    private fun moved(from: SubtitleFit.Place, to: SubtitleFit.Place, atMs: Long) = abs(from.toSubtitle(atMs) - to.toSubtitle(atMs))

    companion object {
        val WINDOWS_MS = longArrayOf(120_000, 180_000, 300_000, 600_000)
        const val BEYOND_DOUBT = 4f
        private const val NEAR_MS = 2_500L
        private const val SAME_MS = 600L
        private const val WORTH_MS = 150L
    }
}
