package com.doghiplayer.data

import android.content.Context
import android.content.res.Configuration
import android.text.TextUtils
import android.view.View
import java.util.Locale

/**
 * Storage sizes as Android's own settings write them (Q2): `Formatter.formatShortFileSize`, in
 * thousands on Android 8 and later, in the app's language rather than the system's. Installed as
 * [com.doghiplayer.i18n.SizeText.platform], the one seam every size on screen goes through.
 */
object AndroidSizeText {

    /** The context the last language was formatted in, kept: making one per size is not cheap. */
    @Volatile
    private var last: Pair<Locale, Context>? = null

    fun install(context: Context) {
        val app = context.applicationContext
        com.doghiplayer.i18n.SizeText.platform = { bytes, locale ->
            plain(android.text.format.Formatter.formatShortFileSize(contextFor(app, locale), bytes), TextUtils.getLayoutDirectionFromLocale(locale))
        }
    }

    /**
     * [size] without the direction marks and odd spaces some Android versions put into it: a line of text
     * drew those as gaps a word wide on an Android 11 television ("The update is     38     MB    from
     * GitHub"). A language read from right to left keeps its marks, which hold number and unit in order.
     */
    internal fun plain(size: String, layoutDirection: Int): String =
        if (layoutDirection == View.LAYOUT_DIRECTION_RTL) size else size.replace(MARKS, "").replace(ODD_SPACES, "\u00A0").trim()

    private val MARKS = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF]")
    private val ODD_SPACES = Regex("[\\u2000-\\u200A\\u202F\\u205F\\u3000]+|[ \\u00A0]{2,}")

    private fun contextFor(app: Context, locale: Locale): Context {
        last?.let { (kept, context) -> if (kept == locale) return context }
        val config = Configuration(app.resources.configuration).apply { setLocale(locale) }
        return app.createConfigurationContext(config).also { last = locale to it }
    }
}
