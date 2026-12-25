package com.doghiplayer.player

import android.content.Context

/** Voices that read text aloud on the device. One call at a time, off the main thread. */
interface SpokenVoice {
    /** How many there are: the first is a man's, the second, where there is one, a woman's. */
    val voices: Int get() = 1

    fun sampleRate(voice: Int): Int

    /** [text] spoken at [speed] (1 is its own), as samples from -1 to 1, or null when it could not be. */
    fun speak(text: String, speed: Float, voice: Int): FloatArray?

    fun close()
}

/** Where a build's Persian voices come from ([com.doghiplayer.BuildVoice]): fetched once, then kept on the device. */
interface SpokenVoiceSource {
    /** What there is still to fetch, in megabytes. */
    fun megabytes(context: Context): Int

    /** Whether this device can run it. */
    fun usable(context: Context): Boolean

    fun ready(context: Context): Boolean

    /** Fetches and unpacks what is missing, saying how far along in per cent; false when that failed. */
    suspend fun fetch(context: Context, progress: (Int) -> Unit): Boolean

    /** Opens it; slow, so never on the main thread. */
    fun open(context: Context): SpokenVoice?
}
