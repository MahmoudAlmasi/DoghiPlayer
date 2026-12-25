package com.doghiplayer

import android.content.Context
import com.doghiplayer.catalog.PersianVoice
import com.doghiplayer.catalog.SileroDetector
import com.doghiplayer.player.SpeechDetector
import com.doghiplayer.player.SpokenVoiceSource

/** Persian subtitles read aloud ([PersianVoice]), and when a film speaks ([SileroDetector]). */
object BuildVoice {
    /** Whether the player has a microphone for spoken commands. */
    val commands: Boolean = true

    val source: SpokenVoiceSource? = PersianVoice

    /** Slow the first time, so never on the main thread. Null where the device cannot run it. */
    fun detector(context: Context): SpeechDetector? = SileroDetector.open(context)
}
