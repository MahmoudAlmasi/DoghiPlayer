package com.doghiplayer.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A Persian voice over the original sound: the Persian subtitle read aloud on the device, each line
 * at its moment, the film turned down under it. The lines of a file are spoken into memory a minute
 * ahead; those of a track inside the video are only known as they show, and are said then. Where
 * there are two voices, the one that speaks is chosen by how high the voice in the film is.
 */
class SubtitleDub(
    private val context: Context,
    private val scope: () -> CoroutineScope,
    private val player: () -> Player?,
    /** The Persian subtitle to read: one over the video or found for it. Null when there is none. */
    private val persian: suspend () -> ShownSubtitle?,
    /** Chooses the video's own Persian track when it has one. */
    private val ownPersian: () -> Boolean,
    /** The pitch heard in the film between two of its moments, 0 when not known. */
    private val pitch: (fromMs: Long, toMs: Long) -> Int,
    private val drawnHere: () -> Boolean,
    private val muted: () -> Boolean,
    /** The share of the viewer's volume the film plays at, 1 for all of it. */
    private val turnDown: (Float) -> Unit,
    private val say: (String) -> Unit,
    private val stopped: () -> Unit = {},
    private val source: SpokenVoiceSource? = com.doghiplayer.BuildVoice.source,
) {
    enum class State { Off, Starting, On }

    var state = State.Off
        private set
    var progress = 0
        private set

    val offered: Boolean get() = source != null && drawnHere() && source.usable(context)
    val installed: Boolean get() = source?.ready(context) == true
    val megabytes: Int get() = source?.megabytes(context) ?: 0

    private val words get() = TwoSubtitleWords.now
    private val handler = Handler(Looper.getMainLooper())
    private var worker: ExecutorCoroutineDispatcher? = null
    private var starting: Job? = null
    private var making: Job? = null

    private var voice: SpokenVoice? = null
    private var file: ShownSubtitle? = null

    /** Each line made ready, once for each voice. */
    private var ready = ConcurrentHashMap<Int, Array<ShortArray>>()
    private var speaking = 0

    @Volatile
    private var atMs = 0L
    private var last = -1
    private var heard = ""

    private var track: AudioTrack? = null
    private var trackEndsAt = 0L
    private var trackPaused = false
    private var level = 1f

    fun toggle() = if (state == State.Off) start() else stop()

    private fun start() {
        val from = source ?: return
        if (!offered) return
        state = State.Starting
        progress = 0
        say(words.dubStarting)
        starting = scope().launch {
            val problem = try {
                prepare(from)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.doghiplayer.platform.JobFailures.handle("subtitleDub", e)
                words.dubFailed
            }
            if (problem != null) {
                stop()
                say(problem)
            } else {
                state = State.On
                say(words.dubOn)
                tick.run()
            }
        }
    }

    /** Null when all is ready, else what to tell the viewer. The subtitle first: without one there is nothing to fetch a voice for. */
    private suspend fun prepare(from: SpokenVoiceSource): String? {
        val own = ownPersian()
        file = if (own) null else persian() ?: return words.dubNoSubtitle
        if (!from.ready(context)) {
            val fetched = from.fetch(context) { done ->
                handler.post {
                    if (state == State.Starting && done / 10 != progress / 10) say(words.dubFetching(done))
                    progress = done
                }
            }
            if (!fetched) return words.dubFetchFailed
        }
        val thread = worker ?: Executors.newSingleThreadExecutor { Thread(it, "subtitle-dub").apply { priority = Thread.NORM_PRIORITY - 1 } }
            .asCoroutineDispatcher().also { worker = it }
        val opened = withContext(thread) { runCatching { from.open(context) }.getOrNull() } ?: return words.dubFailed
        voice = opened
        atMs = player()?.currentPosition?.let { file?.timeOf(it) ?: it } ?: 0L
        file?.let { make(opened, thread, it.subtitle) }
        return null
    }

    /** The file being made ready, to notice when a better one took its place ([ShownSubtitle.subtitle]). */
    private var makingOf: SecondSubtitle? = null

    private fun make(voice: SpokenVoice, thread: ExecutorCoroutineDispatcher, subtitle: SecondSubtitle) {
        making?.cancel()
        makingOf = subtitle
        last = -1
        // A fresh map: a line of the old file still being spoken must not land among the new one's.
        val fresh = ConcurrentHashMap<Int, Array<ShortArray>>()
        ready = fresh
        making = scope().launch(thread) { keepMaking(voice, subtitle.lines, fresh) }
    }

    private suspend fun keepMaking(voice: SpokenVoice, lines: List<SecondSubtitle.Line>, ready: ConcurrentHashMap<Int, Array<ShortArray>>) {
        while (currentCoroutineContext().isActive) {
            val at = atMs
            ready.keys.filter { index -> lines[index].startUs / 1000 !in at - 30_000..at + 2 * DubText.AHEAD_MS }.forEach { ready.remove(it) }
            val index = DubText.toMake(lines, at, ready.keys)
            if (index < 0) {
                delay(250)
                continue
            }
            val text = DubText.spoken(lines[index].text)
            ready[index] = Array(voice.voices) { who -> if (text.isEmpty()) NOTHING else pcm(voice, text, DubText.speed(text, DubText.roomMs(lines, index)), who) }
        }
    }

    private fun pcm(voice: SpokenVoice, text: String, speed: Float, who: Int): ShortArray {
        val samples = runCatching { voice.speak(text, speed, who) }.getOrNull() ?: return NOTHING
        return ShortArray(samples.size) { (samples[it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
    }

    fun stop() {
        handler.removeCallbacks(tick)
        starting?.cancel()
        making?.cancel()
        starting = null
        making = null
        state = State.Off
        file = null
        stopped()
        last = -1
        heard = ""
        makingOf = null
        ready.clear()
        silence()
        level = 1f
        turnDown(1f)
        val done = voice
        voice = null
        val thread = worker
        worker = null
        // Closed on its own thread, after a line it may still be speaking: closing under it would crash.
        if (thread != null) {
            thread.executor.execute { val _ = runCatching { done?.close() } }
            thread.close()
        }
    }

    /** The video's own subtitle as it shows, when that is what is read. */
    fun heard(cues: List<Cue>) {
        val speaker = voice ?: return
        if (state != State.On || file != null) return
        val text = DubText.spoken(cues.mapNotNull { it.text }.joinToString("\n"))
        if (text == heard) return
        heard = text
        if (text.isEmpty() || !DubText.isPersian(text) && text.none { it in '\u0600'..'\u06ff' }) return
        val thread = worker ?: return
        val asked = player()?.currentPosition ?: return
        val who = whoSpeaks(speaker, asked, asked + 700)
        scope().launch {
            val said = withContext(thread) { pcm(speaker, text, DubText.speed(text, text.length * 70L), who) }
            val now = player()?.currentPosition ?: return@launch
            // A seek or a long wait since: the line is gone from the screen.
            if (state == State.On && voice === speaker && heard == text && now - asked in 0..2_000 && player()?.isPlaying == true) play(speaker, said, 0, who)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (state != State.On) return
            step()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private fun step() {
        val video = player()
        val speaker = voice
        if (video == null || speaker == null || !drawnHere()) return silence()
        val reading = file
        val thread = worker
        if (reading != null && thread != null && reading.subtitle !== makingOf) make(speaker, thread, reading.subtitle)
        val now = video.currentPosition
        val at = reading?.timeOf(now) ?: now
        if (abs(at - atMs) > JUMP_MS) {
            silence()
            last = -1
        }
        atMs = at
        if (!video.isPlaying) {
            if (track != null && !trackPaused) {
                val _ = runCatching { track?.pause() }
                trackPaused = true
                trackEndsAt -= android.os.SystemClock.elapsedRealtime()
            }
            return
        }
        if (trackPaused) {
            val _ = runCatching { track?.play() }
            trackPaused = false
            trackEndsAt += android.os.SystemClock.elapsedRealtime()
        }
        if (track != null && android.os.SystemClock.elapsedRealtime() >= trackEndsAt) silence()
        if (reading != null && track == null) {
            val lines = reading.subtitle.lines
            val index = DubText.due(lines, at, last)
            val said = if (index >= 0) ready[index] else null
            if (said != null) {
                last = index
                val who = whoSpeaks(speaker, now - 150, now + 900)
                play(speaker, said[who], DubText.roomMs(lines, index), who)
            }
        }
        val wanted = if (track != null) UNDER else 1f
        if (level != wanted) {
            level = if (wanted < level) maxOf(wanted, level - FADE) else minOf(wanted, level + FADE / 2)
            turnDown(level)
        }
    }

    /** The sound is heard here over a second before it plays, so the start of the line is already known. */
    private fun whoSpeaks(speaker: SpokenVoice, fromMs: Long, toMs: Long): Int {
        val high = pitch(fromMs, toMs)
        speaking = DubText.voiceFor(high, speaking).coerceAtMost(speaker.voices - 1)
        return speaking
    }

    private fun play(speaker: SpokenVoice, said: ShortArray, roomMs: Long, who: Int) {
        if (said.isEmpty() || muted()) return
        silence()
        val rateHz = speaker.sampleRate(who)
        val length = said.size * 1000L / rateHz
        val pace = (player()?.playbackParameters?.speed ?: 1f).coerceIn(0.5f, 2f)
        val tighter = if (roomMs > 0) (length.toFloat() / roomMs).coerceIn(1f, 1.25f) else 1f
        val made = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rateHz).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(said.size * 2)
                .build()
        }.getOrNull() ?: return
        val rate = pace * tighter
        val started = runCatching {
            check(made.write(said, 0, said.size) == said.size)
            val stretched = rate != 1f && runCatching { made.playbackParams = PlaybackParams().setSpeed(rate).setPitch(1f) }.isSuccess
            made.play()
            stretched
        }.getOrElse {
            made.release()
            return
        }
        track = made
        trackPaused = false
        trackEndsAt = android.os.SystemClock.elapsedRealtime() + (length / if (started) rate else 1f).toLong() + 60
    }

    private fun silence() {
        val old = track ?: return
        track = null
        trackPaused = false
        val _ = runCatching {
            old.pause()
            old.flush()
        }
        old.release()
    }

    private companion object {
        val NOTHING = ShortArray(0)
        const val TICK_MS = 40L
        const val JUMP_MS = 1_500L

        /** The film's sound under a spoken line. */
        const val UNDER = 0.22f
        const val FADE = 0.2f
    }
}
