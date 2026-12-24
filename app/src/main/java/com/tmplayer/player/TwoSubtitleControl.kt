package com.tmplayer.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import com.tmplayer.online.DownloadResult
import com.tmplayer.online.OnlineSubtitles
import com.tmplayer.online.OnlineWords
import com.tmplayer.online.SubtitleSuggestion
import com.tmplayer.online.SubtitleTarget
import com.tmplayer.platform.JobFailures
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The subtitles found for the video playing, two at once. The first takes the place of the player's
 * own track, unless the video has one in that language; the second is drawn with it. Both are read
 * here and drawn by the clock, so they can be laid on the voices heard in the video ([SubtitleFit])
 * without the video stopping, and changed for another file when they are of another cut.
 */
@OptIn(UnstableApi::class)
class TwoSubtitleControl(
    private val context: Context,
    private val scope: () -> CoroutineScope,
    private val player: () -> Player?,
    private val files: SubtitleFiles,
    private val target: suspend () -> SubtitleTarget?,
    /** Whether the player on screen draws its subtitles through us: not on a cast, not in VLC. */
    private val drawnHere: () -> Boolean,
    private val redraw: () -> Unit,
    private val say: (String) -> Unit,
    /** Where the sound can be heard, and what the video is remembered as. */
    private val tap: () -> SpeechTap? = { null },
    private val videoKey: () -> String? = { null },
    /** The source that needs no key; tried first. */
    private val open: OpenSubtitleSource = OpenSubtitleSource({ File(context.cacheDir, "open-subtitles") }),
) {
    private val kept by lazy { context.applicationContext.getSharedPreferences("two_subtitles", Context.MODE_PRIVATE) }
    private val places by lazy { context.applicationContext.getSharedPreferences("two_subtitles_places", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val words get() = TwoSubtitleWords.now

    private var first: ShownSubtitle? = null
    private var second: ShownSubtitle? = null

    /** What the Persian voice reads, when that is not one of the two on screen. */
    private var spoken: ShownSubtitle? = null

    private var finding: Job? = null
    private var reading: Job? = null
    private var fitting: Job? = null
    private var ear: SpeechEar? = null
    private var deaf = false

    /** The Persian voice is on, and asks how high the film's voices are ([pitch]). */
    private var voiceOn = false
    private var toldOfFit = false
    private var inFront = true
    private var askedByItself = false
    private var trouble: String? = null

    /** What the open source listed for each language, the likeliest first. */
    private val listed = HashMap<String, List<OpenSubtitleSource.Entry>>()

    val usable: Boolean get() = drawnHere()
    val canSearch: Boolean get() = !com.tmplayer.data.DataSandbox.active && com.tmplayer.data.ChatGate.allowed.value == null
    val busy: Boolean get() = finding?.isActive == true
    val active: Boolean get() = first != null || second != null
    val label: String? get() = second?.subtitle?.label
    val delayMs: Long get() = (second ?: first)?.delayMs ?: 0L

    /** How well the subtitles sit, in words; null when nothing is known of it. */
    val fitWords: String?
        get() {
            val shown = listOfNotNull(first, second).ifEmpty { return null }
            return when {
                shown.all { it.fit == ShownSubtitle.Fit.Matched } -> words.fitDone
                shown.any { it.fit == ShownSubtitle.Fit.Doubtful } -> words.fitDoubtful
                ear != null -> words.fitListening
                else -> null
            }
        }

    // ---- what is kept for every video ----------------------------------------------------------

    /** The two languages looked for, as codes; the first is drawn below unless the places are swapped. */
    val languages: Pair<String, String>
        get() = PAIRS.getOrElse(runCatching { kept.getInt(PAIR, 0) }.getOrDefault(0)) { PAIRS.first() }

    fun nextLanguages() = kept.edit { putInt(PAIR, (PAIRS.indexOf(languages) + 1) % PAIRS.size) }

    var everyVideo: Boolean
        get() = runCatching { kept.getBoolean(EVERY, false) }.getOrDefault(false)
        set(value) = kept.edit { putBoolean(EVERY, value) }

    private val swapped: Boolean get() = runCatching { kept.getBoolean(SWAPPED, false) }.getOrDefault(false)

    fun swap() {
        kept.edit { putBoolean(SWAPPED, !swapped) }
        redraw()
    }

    // ---- what is on screen ---------------------------------------------------------------------

    /** The files over the video that can be the second one: every one but the track playing. */
    fun choices(): List<String> {
        val playing = textTracks().firstOrNull { (group, index) -> group.isTrackSelected(index) }
            ?.let { (group, index) -> group.getTrackFormat(index).label }
        return files.files.mapNotNull { it.label }.distinct().filter { it != playing }
    }

    /** Shows the loaded file called [label] as the second subtitle, or takes it away when it is. */
    fun toggle(label: String) {
        if (second?.subtitle?.label == label) {
            second = null
            redraw()
            return
        }
        val file = files.files.lastOrNull { it.label == label } ?: return
        reading?.cancel()
        reading = scope().launch {
            val read = readLaid(file)
            if (read == null) say(words.unreadable) else {
                second = ShownSubtitle(read)
                follow()
            }
        }
    }

    /** Takes both away. */
    fun clear() {
        reading?.cancel()
        first = null
        second = null
        redraw()
    }

    /** The viewer chose one of the player's own tracks: it takes the first one's place. */
    fun trackChosen() {
        if (first == null) return
        first = null
        redraw()
    }

    /** A new video: nothing of the last one's subtitles or search is kept. */
    fun reset() {
        finding?.cancel()
        fitting?.cancel()
        fitting = null
        askedByItself = false
        toldOfFit = false
        listed.clear()
        spoken = null
        stopListening()
        if (active) clear()
        handler.removeCallbacks(tick)
    }

    /** Earlier (-1) or later (1) by half a second, for both; 0 puts them back. */
    fun step(direction: Int) {
        for (shown in listOfNotNull(first, second)) {
            shown.delayMs = if (direction == 0) 0 else (shown.delayMs + direction * STEP_MS).coerceIn(-MOST_MS, MOST_MS)
        }
        update()
    }

    /** The lines to draw: [main], or what was found in its place, with the second subtitle's own. */
    fun over(main: List<Cue>): List<Cue> {
        if (!active || !drawnHere()) return main
        val lower = first
        val base = if (lower == null) main else listOfNotNull(lower.said?.let { Cue.Builder().setText(it).build() })
        val beside = second ?: return base
        // The one written from right to left goes below: Persian is what this is mostly read in.
        val below = if (lower != null && lower.subtitle.rightToLeft) swapped else beside.subtitle.rightToLeft != swapped
        return TwoSubtitles.over(base, beside.said, secondBelow = below)
    }

    fun pause() {
        inFront = false
        handler.removeCallbacks(tick)
    }

    fun resume() {
        inFront = true
        if (active) follow()
    }

    private val tick = object : Runnable {
        override fun run() {
            update()
            if (active && inFront) handler.postDelayed(this, TICK_MS)
        }
    }

    private fun follow() {
        handler.removeCallbacks(tick)
        tick.run()
        startFitting()
    }

    private fun update() {
        val at = player()?.currentPosition ?: return
        var changed = false
        for (shown in listOfNotNull(first, second)) {
            val now = shown.textAt(at)
            if (now != shown.said) {
                shown.said = now
                changed = true
            }
        }
        if (changed) redraw()
    }

    // ---- laid on the voices --------------------------------------------------------------------

    /** The pitch of the voices heard between two moments of the video, 0 when not known. */
    fun pitch(fromMs: Long, toMs: Long): Int = ear?.heard?.pitch(fromMs, toMs) ?: 0

    private fun stopListening() {
        tap()?.listener = null
        ear?.close()
        ear = null
    }

    /** Listens from now on, and every few seconds lays what is shown on what was heard. */
    private fun startFitting() {
        if (fitting?.isActive == true || deaf) return
        fitting = scope().launch {
            val length = player()?.duration?.takeIf { it > 0 } ?: FALLBACK_LENGTH_MS
            val detector = withContext(Dispatchers.IO) { runCatching { com.tmplayer.BuildVoice.detector(context) }.getOrNull() }
            if (detector == null) {
                deaf = true
                return@launch
            }
            val listening = SpeechEar(detector, length)
            ear = listening
            while (active || spoken != null || voiceOn) {
                // The player is built anew at times, and its sound with it.
                tap()?.let { if (it.listener !== listening) it.listener = listening }
                delay(FIT_MS)
                try {
                    fit(listening.heard)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    JobFailures.handle("subtitleFit", e)
                }
            }
            stopListening()
        }
    }

    private suspend fun fit(heard: SpeechTimeline) {
        val now = player()?.currentPosition ?: return
        val from = maxOf(0L, now - WINDOW_MS)
        val until = now + AHEAD_MS
        for (shown in listOfNotNull(first, second, spoken).distinct()) {
            if (shown.delayMs != 0L || heard.heardBins * SpeechTimeline.BIN_MS.toLong() < shown.judgeAfterMs) continue
            val lines = shown.subtitle.lines
            val found = withContext(Dispatchers.Default) { SubtitleFit.find(heard, lines, from, until) } ?: continue
            when {
                found.sure -> settle(shown, found.place, now)
                // Once it has been laid well, a stretch without much talk does not unsettle it.
                shown.fit == ShownSubtitle.Fit.Matched -> Unit
                found.heardMs >= ENOUGH_MS && found.lines >= 15 -> tryOthers(shown, heard, from, until, now)
            }
        }
    }

    private fun settle(shown: ShownSubtitle, place: SubtitleFit.Place, now: Long) {
        val moved = abs(place.toSubtitle(now) - shown.place.toSubtitle(now))
        val before = shown.fit
        shown.fit = ShownSubtitle.Fit.Matched
        if (moved >= WORTH_MOVING_MS || place.rate != shown.place.rate) shown.place = place
        if (moved >= WORTH_MOVING_MS || before != ShownSubtitle.Fit.Matched) remember(shown)
        if (before != ShownSubtitle.Fit.Matched && !toldOfFit) {
            toldOfFit = true
            say(words.fitDone)
        }
    }

    /** The other files listed in the same language, until one agrees with what was heard. */
    private suspend fun tryOthers(shown: ShownSubtitle, heard: SpeechTimeline, from: Long, until: Long, now: Long) {
        val language = shown.language ?: return doubt(shown, heard)
        var best: Triple<OpenSubtitleSource.Entry, SecondSubtitle, SubtitleFit.Found>? = null
        for ((index, entry) in listed[language].orEmpty().withIndex().filter { it.value.id != shown.id }.take(OTHERS)) {
            val read = readListed(entry, language, index) ?: continue
            val found = withContext(Dispatchers.Default) { SubtitleFit.find(heard, read.lines, from, until) } ?: continue
            if (found.sure && found.agrees > (best?.third?.agrees ?: 0f)) best = Triple(entry, read, found)
            if (found.sure && found.agrees >= PLAIN) break
        }
        val (entry, read, found) = best ?: return doubt(shown, heard)
        // The viewer may have moved or replaced it while the others were fetched.
        if (shown.delayMs != 0L || listOfNotNull(first, second, spoken).none { it === shown }) return
        shown.subtitle = read
        shown.id = entry.id
        shown.place = found.place
        settle(shown, found.place, now)
        update()
    }

    private fun doubt(shown: ShownSubtitle, heard: SpeechTimeline) {
        shown.fit = ShownSubtitle.Fit.Doubtful
        shown.judgeAfterMs = heard.heardBins * SpeechTimeline.BIN_MS * 2L
    }

    /** Where a found file was laid is kept, so the video has it at once the next time. */
    private fun remember(shown: ShownSubtitle) {
        val key = placeKey(shown.language) ?: return
        val id = shown.id ?: return
        runCatching {
            if (places.all.size > MOST_PLACES) places.edit { clear() }
            places.edit { putString(key, "$id|${shown.place.shiftMs}|${shown.place.rate}") }
        }
    }

    private fun placeKey(language: String?): String? = videoKey()?.let { video -> language?.let { "$video|$it" } }

    private fun remembered(language: String): Pair<String, SubtitleFit.Place>? {
        val parts = runCatching { places.getString(placeKey(language) ?: return null, null) }.getOrNull()?.split('|') ?: return null
        val shift = parts.getOrNull(1)?.toLongOrNull()?.takeIf { abs(it) <= 600_000 } ?: return null
        val rate = parts.getOrNull(2)?.toDoubleOrNull()?.takeIf { it in 0.9..1.1 } ?: return null
        return parts[0] to SubtitleFit.Place(shift, rate)
    }

    // ---- both in one press ---------------------------------------------------------------------

    /** "For every video": looks for the two once as a video starts. False when it is not switched on. */
    fun startByItself(): Boolean {
        if (!everyVideo || !usable || !canSearch) return false
        if (!askedByItself && !active) {
            askedByItself = true
            find()
        }
        return true
    }

    fun find() = search { findNow() }

    private fun shownIn(language: String): ShownSubtitle? = listOfNotNull(first, second).firstOrNull { it.language == language }

    /** Whether there is another file in [language] to try when the one shown is of another cut. */
    fun hasAnother(language: String): Boolean = shownIn(language) != null && (listed[language]?.size ?: 0) > 1

    /** Shows the next file found in [language] in the place of the last. */
    fun another(language: String) = search {
        val shown = shownIn(language) ?: return@search words.none
        val entries = listed[language].orEmpty()
        val at = entries.indexOfFirst { it.id == shown.id }
        for (step in 1..minOf(entries.size - 1, OPEN_TRIES)) {
            val index = (at + step) % entries.size
            val read = readListed(entries[index], language, index) ?: continue
            shown.subtitle = read
            shown.id = entries[index].id
            shown.place = SubtitleFit.Place(0)
            shown.fit = ShownSubtitle.Fit.Unknown
            shown.delayMs = 0
            shown.judgeAfterMs = 0
            update()
            return@search read.label
        }
        words.none
    }

    private fun search(work: suspend () -> String) {
        if (busy) return
        say(words.searching)
        finding = scope().launch {
            val answer = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                JobFailures.handle("twoSubtitles", e)
                words.none
            }
            say(answer)
        }
    }

    private suspend fun findNow(): String {
        val video = target() ?: return words.none
        val (one, other) = languages
        // The video's own track is used where it has one: it is of this very cut.
        val mainLanguage = if (ownTrack(one) == null && ownTrack(other) != null) other else one
        val besideLanguage = if (mainLanguage == one) other else one
        val own = ownTrack(mainLanguage)
        trouble = null
        val main = if (own != null) null else fetch(mainLanguage, video)
        val beside = fetch(besideLanguage, video)
        if (own != null) select(own)
        val hasMain = own != null || main != null
        if (!hasMain && beside == null) return trouble ?: words.none
        first = if (own != null) null else main ?: beside
        second = if (hasMain) beside else null
        if (first != null) hidePlayersOwn()
        follow()
        return when {
            hasMain && beside != null -> words.both
            else -> words.only(OnlineSubtitles.languageName(if (hasMain) mainLanguage else besideLanguage))
        }
    }

    private suspend fun fetch(language: String, video: SubtitleTarget): ShownSubtitle? = fetchOpen(language, video) ?: fetchOnline(language, video)

    /** The file this video had before, else the first from the open source that is of a video this long. */
    private suspend fun fetchOpen(language: String, video: SubtitleTarget): ShownSubtitle? {
        val entries = listed[language] ?: run {
            val all = open.search(video)
            if (all == null) {
                trouble = words.noAnswer
                return null
            }
            withContext(Dispatchers.Default) { OpenSubtitleSource.ranked(all, language, video.fileName) }.also { listed[language] = it }
        }
        remembered(language)?.let { (id, place) ->
            val index = entries.indexOfFirst { it.id == id }
            val read = if (index >= 0) readListed(entries[index], language, index) else null
            if (read != null) return ShownSubtitle(read, language, id).also {
                it.place = place
                it.fit = ShownSubtitle.Fit.Matched
            }
        }
        for ((index, entry) in entries.withIndex().take(OPEN_TRIES)) {
            val read = readListed(entry, language, index) ?: continue
            if (OpenSubtitleSource.covers(read.endMs, video.durationMs)) return ShownSubtitle(read, language, entry.id)
        }
        return null
    }

    private suspend fun readListed(entry: OpenSubtitleSource.Entry, language: String, index: Int): SecondSubtitle? {
        val file = open.fetch(entry) ?: return null
        return readFile(file, OnlineSubtitles.languageName(language) + "  ·  " + (index + 1), ExternalSubtitle.MIME_SUBRIP)
    }

    /** OpenSubtitles by its own service, in a build that has a key for it. */
    private suspend fun fetchOnline(language: String, video: SubtitleTarget): ShownSubtitle? {
        val online = OnlineSubtitles.current?.takeIf { it.inBuild } ?: return null
        val found = online.search(video.copy(languages = listOf(language)))
        found.notice?.let { trouble = OnlineWords.notice(it) }
        for (hit in SubtitleSuggestion.candidates(found.hits, language, emptySet(), online.store.now.includeMachine).take(TRIES)) {
            when (val done = online.download(hit, video)) {
                is DownloadResult.Done -> {
                    val mime = ExternalSubtitle.mimeTypeOf(ExternalSubtitle.extensionOf(done.file.name)) ?: continue
                    readFile(done.file, OnlineSubtitles.label(hit), mime)?.let { return ShownSubtitle(it, language) }
                }
                is DownloadResult.Failed -> trouble = OnlineWords.notice(done.notice)
            }
        }
        return null
    }

    // ---- the Persian text the voice reads ------------------------------------------------------

    /** Chooses the video's own Persian track, when it has one. */
    fun chooseOwnPersian(): Boolean {
        val own = ownTrack(PERSIAN)?.takeIf { (group, index) -> group.getTrackFormat(index).label !in files.files.map { it.label } } ?: return false
        first = null
        voiceOn = true
        select(own)
        startFitting()
        return true
    }

    /** A Persian subtitle over the video already, else one found for it; it is laid on the voices like those on screen. */
    suspend fun persian(): ShownSubtitle? {
        val there = listOfNotNull(first, second).firstOrNull { DubText.isPersian(it.subtitle) }
            ?: files.files.asReversed().firstNotNullOfOrNull { file -> readLaid(file)?.takeIf { DubText.isPersian(it) } }?.let { ShownSubtitle(it) }
            ?: if (canSearch) target()?.let { fetch(PERSIAN, it) } else null
        if (there == null) return null
        voiceOn = true
        if (listOfNotNull(first, second).none { it === there }) spoken = there
        startFitting()
        return there
    }

    /** The voice is off: nothing is laid for it any more. */
    fun voiceStopped() {
        voiceOn = false
        spoken = null
    }

    private suspend fun readLaid(file: androidx.media3.common.MediaItem.SubtitleConfiguration): SecondSubtitle? {
        val path = file.uri.path ?: return null
        return readFile(File(path), file.label.orEmpty(), file.mimeType ?: return null)
    }

    private suspend fun readFile(file: File, label: String, mime: String): SecondSubtitle? = withContext(Dispatchers.IO) {
        runCatching { file.takeIf { it.length() in 1..ExternalSubtitle.MAX_BYTES }?.readBytes() }.getOrNull()?.let { SecondSubtitle.read(label, it, mime) }
    }

    // ---- the player's own tracks ---------------------------------------------------------------

    private fun textTracks(): List<Pair<Tracks.Group, Int>> =
        player()?.currentTracks?.groups.orEmpty().filter { it.type == C.TRACK_TYPE_TEXT }
            .flatMap { group -> (0 until group.length).map { group to it } }

    private fun ownTrack(language: String): Pair<Tracks.Group, Int>? = textTracks().firstOrNull { (group, index) ->
        val format = group.getTrackFormat(index)
        group.isTrackSupported(index) && format.selectionFlags and C.SELECTION_FLAG_FORCED == 0 && TrackLanguages.same(format.language, language)
    }

    private fun select(track: Pair<Tracks.Group, Int>) {
        val exo = player() ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(track.first.mediaTrackGroup, track.second))
            .build()
    }

    /** The first found takes its place, so its lines are not decoded for nothing. */
    private fun hidePlayersOwn() {
        val exo = player() ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
    }

    private companion object {
        val PAIRS = listOf("fa" to "de", "fa" to "en", "de" to "en")
        const val PAIR = "pair"
        const val EVERY = "every_video"
        const val SWAPPED = "swapped"
        const val TICK_MS = 100L
        const val STEP_MS = 500L
        const val MOST_MS = 60_000L

        /** A file that does not download is passed over for the next, but a keyed service's downloads are few. */
        const val TRIES = 2
        const val OPEN_TRIES = 5
        const val OTHERS = 8
        const val PERSIAN = "fa"

        const val FIT_MS = 10_000L
        const val WINDOW_MS = 600_000L

        /** The sound is heard here a little before it plays. */
        const val AHEAD_MS = 5_000L

        /** Speech heard for this long without agreeing: the others are tried. */
        const val ENOUGH_MS = 170_000L
        const val WORTH_MOVING_MS = 200L
        const val PLAIN = 0.6f
        const val MOST_PLACES = 600
        const val FALLBACK_LENGTH_MS = 4 * 3_600_000L
    }
}
