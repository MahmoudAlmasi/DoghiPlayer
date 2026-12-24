package com.tmplayer

import android.content.Context
import com.tmplayer.doghi.PersianVoice
import com.tmplayer.doghi.SileroDetector
import com.tmplayer.player.SpeechDetector
import com.tmplayer.player.SpokenVoiceSource

/** The DoghiPlayer build reads Persian subtitles aloud ([PersianVoice]) and hears when a film speaks ([SileroDetector]). */
object BuildVoice {
    /** Whether the player has a microphone for spoken commands. */
    val commands: Boolean = true

    val source: SpokenVoiceSource? = PersianVoice

    /** Slow the first time, so never on the main thread. Null where the device cannot run it. */
    fun detector(context: Context): SpeechDetector? = SileroDetector.open(context)
}
