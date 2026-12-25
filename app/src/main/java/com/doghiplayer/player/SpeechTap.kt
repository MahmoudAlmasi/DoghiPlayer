package com.doghiplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Tells speech from everything else in 32 ms of sound at a time. Not thread safe. */
interface SpeechDetector {
    /** How likely [frame], [SpeechFrames.FRAME] samples at 16 kHz, has someone speaking in it. */
    fun likelihood(frame: FloatArray): Float

    /** The next frame does not follow the last one. */
    fun jump()

    fun close()
}

/**
 * Decoded sound of any shape as single channel frames at 16 kHz, each with its moment in the video.
 * Of surround sound only the centre is taken, which is where a film's dialogue is mixed.
 */
class SpeechFrames(
    private val sampleRate: Int,
    private val channels: Int,
    private val encoding: Int,
    private val onJump: () -> Unit,
    private val onFrame: (startMs: Long, frame: FloatArray) -> Unit,
) {
    private var frame = FloatArray(FRAME)
    private var filled = 0
    private var sum = 0f
    private var count = 0
    private var phase = 0
    private var expectedUs = Long.MIN_VALUE

    /** The moment of the first sample of the frame being filled, in samples of 16 kHz since [anchorUs]. */
    private var anchorUs = 0L
    private var made = 0L

    private val sampleBytes = when (encoding) {
        C.ENCODING_PCM_16BIT -> 2
        C.ENCODING_PCM_24BIT -> 3
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
        else -> 0
    }

    val readable: Boolean get() = sampleBytes > 0 && channels in 1..16 && sampleRate in 8_000..400_000

    /** Reads what is in [sound] without taking it: its position stays where it was. */
    fun put(sound: ByteBuffer, atUs: Long) {
        if (!readable) return
        val bytes = sound.duplicate().order(ByteOrder.nativeOrder())
        val samples = bytes.remaining() / (sampleBytes * channels)
        if (expectedUs == Long.MIN_VALUE || kotlin.math.abs(atUs - expectedUs) > JUMP_US) {
            filled = 0
            sum = 0f
            count = 0
            phase = 0
            anchorUs = atUs
            made = 0
            onJump()
        }
        expectedUs = atUs + samples * 1_000_000L / sampleRate
        val centre = if (channels == 3 || channels >= 5) 2 else -1
        var at = bytes.position()
        repeat(samples) {
            val value = if (centre >= 0) sample(bytes, at + centre * sampleBytes) else {
                var all = 0f
                for (channel in 0 until channels) all += sample(bytes, at + channel * sampleBytes)
                all / channels
            }
            at += sampleBytes * channels
            sum += value
            count++
            phase += RATE
            while (phase >= sampleRate) {
                phase -= sampleRate
                push(if (count > 0) sum / count else value)
                sum = 0f
                count = 0
            }
        }
    }

    private fun push(value: Float) {
        frame[filled++] = value
        if (filled < FRAME) return
        onFrame((anchorUs + made * 1_000_000L / RATE) / 1000, frame)
        made += FRAME
        frame = FloatArray(FRAME)
        filled = 0
    }

    private fun sample(bytes: ByteBuffer, at: Int): Float = when (encoding) {
        C.ENCODING_PCM_16BIT -> bytes.getShort(at) / 32_768f
        C.ENCODING_PCM_24BIT -> ((bytes.get(at).toInt() and 0xFF) or ((bytes.get(at + 1).toInt() and 0xFF) shl 8) or (bytes.get(at + 2).toInt() shl 16)) / 8_388_608f
        C.ENCODING_PCM_32BIT -> bytes.getInt(at) / 2_147_483_648f
        else -> bytes.getFloat(at).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
    }

    companion object {
        const val RATE = 16_000
        const val FRAME = 512
        const val FRAME_MS = 32
        private const val JUMP_US = 80_000L
    }
}

/** How high a voice is, by the shortest delay at which the sound repeats itself. */
object VoicePitch {
    private const val LOW_HZ = 70
    private const val HIGH_HZ = 350

    /** The pitch of [sound] at 16 kHz in Hz, or 0 where it has none that is plain. */
    fun of(sound: FloatArray): Int {
        val longest = SpeechFrames.RATE / LOW_HZ
        val shortest = SpeechFrames.RATE / HIGH_HZ
        val length = sound.size - longest
        if (length < longest) return 0
        var energy = 0f
        for (i in 0 until length) energy += sound[i] * sound[i]
        if (energy < length * 1e-5f) return 0
        val alike = FloatArray(longest + 1)
        var best = 0f
        for (delay in shortest..longest) {
            var product = 0f
            var other = 0f
            var i = 0
            while (i < length) {
                product += sound[i] * sound[i + delay]
                other += sound[i + delay] * sound[i + delay]
                i += 2
            }
            alike[delay] = if (other <= 0f) 0f else product / kotlin.math.sqrt(energy / 2 * other)
            best = maxOf(best, alike[delay])
        }
        if (best < 0.6f) return 0
        // The top of the first rise nearly as good as the best: twice the delay repeats just as well.
        var delay = shortest
        while (delay <= longest && alike[delay] < best * 0.9f) delay++
        var top = delay
        while (delay <= longest && alike[delay] >= best * 0.9f) {
            if (alike[delay] > alike[top]) top = delay
            delay++
        }
        // At the very ends there is no top, only the slope of one outside the voice's range.
        if (top in shortest + 1 until longest) return SpeechFrames.RATE / top
        return 0
    }
}

/** Hands a copy of the sound on its way to the speaker to whoever [listener] is; costs nothing while nobody is. */
@OptIn(UnstableApi::class)
class SpeechTap(sink: AudioSink) : ForwardingAudioSink(sink) {
    /** Called on the player's own thread, so it must not take long. The time is the video's own. */
    fun interface Listener {
        fun onSound(format: Format, sound: ByteBuffer, atUs: Long)
    }

    @Volatile
    var listener: Listener? = null

    private var format: Format? = null
    private var refusedAt = Long.MIN_VALUE

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        super.configure(audioSinkConfig)
        format = audioSinkConfig.format.takeIf { it.sampleMimeType == MimeTypes.AUDIO_RAW }
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        val sound = format
        val to = listener
        // A buffer the sink had no room for is handed over again: it is heard once.
        if (to != null && sound != null && presentationTimeUs != refusedAt) {
            val at = if (presentationTimeUs >= PLAYER_START_US) presentationTimeUs - PLAYER_START_US else presentationTimeUs
            val _ = runCatching { to.onSound(sound, buffer, at) }
        }
        val taken = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        refusedAt = if (taken) Long.MIN_VALUE else presentationTimeUs
        return taken
    }

    private companion object {
        /** Where Media3 starts the clock its renderers and sinks count in. */
        const val PLAYER_START_US = 1_000_000_000_000L
    }
}
