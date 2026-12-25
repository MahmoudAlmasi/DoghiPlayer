package com.doghiplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Listens to the video as it plays and keeps when someone speaks in it, and how high. The player's
 * thread only copies the sound; the listening is done on a thread of its own, and sound it has no
 * time for is let go rather than waited for.
 */
@OptIn(UnstableApi::class)
class SpeechEar(private val detector: SpeechDetector, lengthMs: Long) : SpeechTap.Listener {
    val heard = SpeechTimeline(lengthMs)

    private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, ArrayBlockingQueue(WAITING)) { work ->
        Thread(work, "speech-ear").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    private var frames: SpeechFrames? = null
    private var shape: Triple<Int, Int, Int>? = null

    // The worker's own.
    private var before = FloatArray(SpeechFrames.FRAME)

    override fun onSound(format: Format, sound: ByteBuffer, atUs: Long) {
        val now = Triple(format.sampleRate, format.channelCount, format.pcmEncoding)
        if (now != shape) {
            shape = now
            frames = SpeechFrames(now.first, now.second, now.third, ::jumped, ::hear).takeIf { it.readable }
        }
        frames?.put(sound, atUs)
    }

    private fun jumped() = later {
        detector.jump()
        before.fill(0f)
    }

    private fun hear(startMs: Long, frame: FloatArray) = later {
        val likelihood = detector.likelihood(frame)
        if (likelihood >= 0f) heard.put(startMs + SpeechFrames.FRAME_MS / 2, likelihood, if (likelihood > 0.6f) VoicePitch.of(before + frame) else 0)
        before = frame
    }

    private fun later(work: () -> Unit) {
        try {
            worker.execute { val _ = runCatching(work) }
        } catch (_: RejectedExecutionException) {
            // Too slow for a moment, or closed.
        }
    }

    /** Ends it; the detector closes on its own thread, after the frame it may be on. */
    fun close() {
        worker.queue.clear()
        later { detector.close() }
        worker.shutdown()
    }

    private companion object {
        /** About ten seconds of frames. */
        const val WAITING = 320
    }
}
