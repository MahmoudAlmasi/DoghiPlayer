package com.doghiplayer.catalog

import android.content.Context
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.doghiplayer.platform.Logger
import com.doghiplayer.player.SpeechDetector
import com.doghiplayer.player.SpeechFrames

/** Silero's speech detector (MIT, github.com/snakers4/silero-vad), run by the engine the voices use. */
internal class SileroDetector private constructor(private val model: Vad) : SpeechDetector {
    override fun likelihood(frame: FloatArray): Float = if (frame.size == SpeechFrames.FRAME) model.compute(frame) else -1f

    override fun jump() = model.reset()

    override fun close() = model.release()

    companion object {
        private const val ASSET = "silero_vad.onnx"

        fun open(context: Context): SpeechDetector? {
            if (!PersianVoice.usable(context)) return null
            return try {
                val silero = SileroVadModelConfig(model = ASSET, windowSize = SpeechFrames.FRAME)
                SileroDetector(Vad(context.applicationContext.assets, VadModelConfig(sileroVadModelConfig = silero, sampleRate = SpeechFrames.RATE, numThreads = 1)))
            } catch (e: Exception) {
                Logger.w("DoghiPlayer", "the speech detector could not be opened", e)
                null
            } catch (e: LinkageError) {
                Logger.w("DoghiPlayer", "the speech engine does not run on this device", e)
                null
            }
        }
    }
}
