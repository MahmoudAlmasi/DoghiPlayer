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
import com.tmplayer.online.SubtitleHit
import com.tmplayer.online.SubtitleSuggestion
import com.tmplayer.online.SubtitleTarget
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The second subtitle of the video playing: found online together with the first in one press, or
 * any file already laid over the video. The first stays the player's own track; this one is read
 * here and its line is handed to [over] by the clock.
 */
@OptIn(UnstableApi::class)
class TwoSubtitleControl(
    context: Context,
    private val scope: () -> CoroutineScope,
    private val player: () -> Player?,
    private val files: SubtitleFiles,
    private val target: suspend () -> SubtitleTarget?,
    /** Whether the player on screen draws its subtitles through us: not on a cast, not in VLC. */
    private val drawnHere: () -> Boolean,
    private val redraw: () -> Unit,
    private val say: (String) -> Unit,
    /** The source that needs no key; tried first. */
    private val open: OpenSubtitleSource = OpenSubtitleSource({ File(context.cacheDir, "open-subtitles") }),
) {
    private val kept by lazy { context.applicationContext.getSharedPreferences("two_subtitles", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val words get() = TwoSubtitleWords.now

    private var second: SecondSubtitle? = null
    private var said: String? = null
    private var finding: Job? = null
    private var reading: Job? = null
    private var inFront = true
    private var askedByItself = false

    /** What the open source listed for each language, and which of them was last shown. */
    private val listed = HashMap<String, List<OpenSubtitleSource.Entry>>()
    private val shown = HashMap<String, Int>()
    private var secondLanguage: String? = null

    val usable: Boolean get() = drawnHere()
    val canSearch: Boolean get() = !com.tmplayer.data.DataSandbox.active && com.tmplayer.data.ChatGate.allowed.value == null
    val busy: Boolean get() = finding?.isActive == true
    val label: String? get() = second?.label
    var delayMs: Long = 0
        private set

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

    // ---- the second subtitle -------------------------------------------------------------------

    /** The files over the video that can be the second one: every one but the track playing. */
    fun choices(): List<String> {
        val playing = textTracks().firstOrNull { (group, index) -> group.isTrackSelected(index) }
            ?.let { (group, index) -> group.getTrackFormat(index).label }
        return files.files.mapNotNull { it.label }.distinct().filter { it != playing }
    }

    /** Shows the loaded file called [label] as the second subtitle, or takes it away when it is. */
    fun toggle(label: String) {
        if (second?.label == label) return clear()
        val file = files.files.lastOrNull { it.label == label } ?: return
        val path = file.uri.path ?: return
        val mime = file.mimeType ?: return
        reading?.cancel()
        reading = scope().launch { if (!show(File(path), mime, label)) say(words.unreadable) }
    }

    fun clear() {
        handler.removeCallbacks(tick)
        reading?.cancel()
        second = null
        said = null
        delayMs = 0
        redraw()
    }

    /** A new video: nothing of the last one's subtitles or search is kept. */
    fun reset() {
        finding?.cancel()
        askedByItself = false
        listed.clear()
        shown.clear()
        secondLanguage = null
        if (second != null) clear()
    }

    /** Earlier (-1) or later (1) by half a second; 0 puts it back. */
    fun step(direction: Int) {
        delayMs = if (direction == 0) 0 else (delayMs + direction * STEP_MS).coerceIn(-MOST_MS, MOST_MS)
        update()
    }

    /** The lines to draw: [main], with the second subtitle's own when there is one. */
    fun over(main: List<Cue>): List<Cue> {
        val now = second ?: return main
        if (!drawnHere()) return main
        // The one written from right to left goes below: Persian is what this is mostly read in.
        return TwoSubtitles.over(main, said, secondBelow = now.rightToLeft != swapped)
    }

    fun pause() {
        inFront = false
        handler.removeCallbacks(tick)
    }

    fun resume() {
        inFront = true
        if (second != null) follow()
    }

    private suspend fun show(file: File, mime: String, label: String): Boolean {
        val read = withContext(Dispatchers.IO) {
            runCatching { file.takeIf { it.length() in 1..ExternalSubtitle.MAX_BYTES.toLong() }?.readBytes() }.getOrNull()
                ?.let { SecondSubtitle.read(label, it, mime) }
        } ?: return false
        second = read
        delayMs = 0
        follow()
        return true
    }

    private val tick = object : Runnable {
        override fun run() {
            update()
            if (second != null && inFront) handler.postDelayed(this, TICK_MS)
        }
    }

    private fun follow() {
        handler.removeCallbacks(tick)
        tick.run()
    }

    private fun update() {
        val at = player()?.currentPosition ?: return
        val now = second?.textAt(at - delayMs)
        if (now == said) return
        said = now
        redraw()
    }

    // ---- both in one press ---------------------------------------------------------------------

    /** "For every video": looks for the two once as a video starts. False when it is not switched on. */
    fun startByItself(): Boolean {
        if (!everyVideo || !usable || !canSearch) return false
        if (!askedByItself && second == null) {
            askedByItself = true
            find()
        }
        return true
    }

    fun find() = search { findNow() }

    /** Whether there is another file in [language] to try when the one shown is out of time. */
    fun hasAnother(language: String): Boolean = (listed[language]?.size ?: 0) > (shown[language] ?: 0) + 1

    /** Shows the next file found in [language] in the place of the last. */
    fun another(language: String) = search {
        val video = target() ?: return@search words.none
        val got = fetchOpen(language, video, (shown[language] ?: -1) + 1) ?: return@search words.none
        if (secondLanguage == language) {
            if (show(got.file, ExternalSubtitle.MIME_SUBRIP, got.label)) got.label else words.unreadable
        } else {
            lay(got)
            got.label
        }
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
                com.tmplayer.platform.JobFailures.handle("twoSubtitles", e)
                words.none
            }
            say(answer)
        }
    }

    private class Got(val file: File, val label: String)

    private suspend fun findNow(): String {
        val video = target() ?: return words.none
        val (first, other) = languages
        // The video's own track is used where it has one, and then no download is spent on it.
        val mainLanguage = if (ownTrack(first) == null && ownTrack(other) != null) other else first
        val beside = if (mainLanguage == first) other else first
        val own = ownTrack(mainLanguage)
        val main = if (own != null) null else fetch(mainLanguage, video)
        val extra = fetch(beside, video)
        if (own != null) select(own) else main?.let(::lay)
        val hasMain = own != null || main != null
        return when {
            hasMain && extra != null -> {
                val mime = ExternalSubtitle.mimeTypeOf(ExternalSubtitle.extensionOf(extra.file.name))
                if (mime != null && show(extra.file, mime, extra.label)) {
                    secondLanguage = beside
                    words.both
                } else {
                    words.unreadable
                }
            }
            hasMain -> words.only(OnlineSubtitles.languageName(mainLanguage))
            extra != null -> {
                lay(extra)
                words.only(OnlineSubtitles.languageName(beside))
            }
            else -> trouble ?: words.none
        }.also { trouble = null }
    }

    private var trouble: String? = null

    private suspend fun fetch(language: String, video: SubtitleTarget): Got? = fetchOpen(language, video, 0) ?: fetchOnline(language, video)

    /** The first file from the open source, from the [from]th on, that is of a video this long. */
    private suspend fun fetchOpen(language: String, video: SubtitleTarget, from: Int): Got? {
        val entries = listed[language] ?: run {
            val all = open.search(video)
            if (all == null) {
                trouble = words.noAnswer
                return null
            }
            withContext(Dispatchers.Default) { OpenSubtitleSource.ranked(all, language, video.fileName) }.also { listed[language] = it }
        }
        for (index in from until minOf(entries.size, from + OPEN_TRIES)) {
            val file = open.fetch(entries[index]) ?: continue
            val label = OnlineSubtitles.languageName(language) + "  ·  " + (index + 1)
            val read = withContext(Dispatchers.IO) { runCatching { SecondSubtitle.read(label, file.readBytes(), ExternalSubtitle.MIME_SUBRIP) }.getOrNull() }
            if (read == null || !OpenSubtitleSource.covers(read.endMs, video.durationMs)) continue
            shown[language] = index
            return Got(file, label)
        }
        return null
    }

    /** OpenSubtitles by its own service, in a build that has a key for it. */
    private suspend fun fetchOnline(language: String, video: SubtitleTarget): Got? {
        val online = OnlineSubtitles.current?.takeIf { it.inBuild } ?: return null
        val found = online.search(video.copy(languages = listOf(language)))
        found.notice?.let { trouble = OnlineWords.notice(it) }
        for (hit in SubtitleSuggestion.candidates(found.hits, language, emptySet(), online.store.now.includeMachine).take(TRIES)) {
            when (val done = online.download(hit, video)) {
                is DownloadResult.Done -> return Got(done.file, nameOf(hit))
                is DownloadResult.Failed -> trouble = OnlineWords.notice(done.notice)
            }
        }
        return null
    }

    // ---- the Persian text the voice reads ------------------------------------------------------

    /** Chooses the video's own Persian track, when it has one. */
    fun chooseOwnPersian(): Boolean {
        val own = ownTrack(PERSIAN)?.takeIf { (group, index) -> group.getTrackFormat(index).label !in files.files.map { it.label } } ?: return false
        select(own)
        return true
    }

    /** A Persian subtitle over the video already, else one found for it. */
    suspend fun persian(): SecondSubtitle? {
        second?.takeIf { DubText.isPersian(it) }?.let { return it }
        for (file in files.files.asReversed()) {
            readLaid(file)?.takeIf { DubText.isPersian(it) }?.let { return it }
        }
        if (!canSearch) return null
        val video = target() ?: return null
        val got = fetch(PERSIAN, video) ?: return null
        return withContext(Dispatchers.IO) {
            val mime = ExternalSubtitle.mimeTypeOf(ExternalSubtitle.extensionOf(got.file.name)) ?: return@withContext null
            runCatching { SecondSubtitle.read(got.label, got.file.readBytes(), mime) }.getOrNull()
        }
    }

    private suspend fun readLaid(file: androidx.media3.common.MediaItem.SubtitleConfiguration): SecondSubtitle? = withContext(Dispatchers.IO) {
        val path = file.uri.path ?: return@withContext null
        val mime = file.mimeType ?: return@withContext null
        runCatching { SecondSubtitle.read(file.label.orEmpty(), File(path).readBytes(), mime) }.getOrNull()
    }

    private fun nameOf(hit: SubtitleHit): String = OnlineSubtitles.label(hit)

    /** Lays a found file over the video as its own track, once however often it is found. */
    private fun lay(got: Got) {
        val there = textTracks().firstOrNull { (group, index) -> group.getTrackFormat(index).label == got.label }
        if (there != null) select(there) else files.attachFile(got.file, got.label)
    }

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

    private companion object {
        val PAIRS = listOf("fa" to "de", "fa" to "en", "de" to "en")
        const val PAIR = "pair"
        const val EVERY = "every_video"
        const val SWAPPED = "swapped"
        const val TICK_MS = 100L
        const val STEP_MS = 500L
        const val MOST_MS = 60_000L

        /** A file that does not download is passed over for the next, but the day's downloads are few. */
        const val TRIES = 2
        const val OPEN_TRIES = 5
        const val PERSIAN = "fa"
    }
}
