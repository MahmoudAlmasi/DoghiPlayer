package com.tmplayer.player

import android.content.Context

/** A voice that reads text aloud on the device. One call at a time, off the main thread. */
interface SpokenVoice {
    val sampleRate: Int

    /** [text] spoken at [speed] (1 is its own), as samples from -1 to 1, or null when it could not be. */
    fun speak(text: String, speed: Float): FloatArray?

    fun close()
}

/** Where a build's Persian voice comes from ([com.tmplayer.BuildVoice]): fetched once, then kept on the device. */
interface SpokenVoiceSource {
    val megabytes: Int

    /** Whether this device can run it. */
    fun usable(context: Context): Boolean

    fun ready(context: Context): Boolean

    /** Fetches and unpacks it, saying how far along in per cent; false when that failed. */
    suspend fun fetch(context: Context, progress: (Int) -> Unit): Boolean

    /** Opens it; slow, so never on the main thread. */
    fun open(context: Context): SpokenVoice?
}
