package com.doghiplayer

import android.content.Context
import com.doghiplayer.player.SpeechDetector
import com.doghiplayer.player.SpokenVoiceSource

/** A build with -PdoghiHome=chats: no voice to read subtitles aloud, and none listened for. */
object BuildVoice {
    val commands: Boolean = false

    val source: SpokenVoiceSource? = null

    fun detector(context: Context): SpeechDetector? = null
}
