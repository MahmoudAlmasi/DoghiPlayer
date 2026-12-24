package com.tmplayer

import com.tmplayer.doghi.PersianVoice
import com.tmplayer.player.SpokenVoiceSource

/** The DoghiPlayer build reads Persian subtitles aloud with [PersianVoice]. */
object BuildVoice {
    val source: SpokenVoiceSource? = PersianVoice
}
