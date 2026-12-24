package com.tmplayer

import android.content.Context
import com.tmplayer.player.SpeechDetector
import com.tmplayer.player.SpokenVoiceSource

/** Every build but DoghiPlayer's: no voice to read subtitles aloud, and none listened for. */
object BuildVoice {
    val commands: Boolean = false

    val source: SpokenVoiceSource? = null

    fun detector(context: Context): SpeechDetector? = null
}
