package com.tmplayer.i18n

import kotlin.concurrent.Volatile

/**
 * The name this build goes by and where its source is. TMPlayer's own unless the app sets them at
 * start-up, before any text is read (Android: `-PtmBrand`, see app/build.gradle.kts), so a renamed
 * build needs no change in the language catalogs.
 */
object Brand {
    const val ORIGINAL = "TMPlayer"
    const val ORIGINAL_SOURCE = "https://github.com/dracu-lah/TMPlayer"

    @Volatile
    var name: String = ORIGINAL

    @Volatile
    var source: String = ORIGINAL_SOURCE

    /** True in a build that goes by another name, which credits the original in About. */
    val renamed: Boolean get() = name != ORIGINAL

    // Not after a slash: "Movies/TMPlayer" and "Pictures/TMPlayer" are folders that keep their name.
    private val word = Regex("(^|[^/])$ORIGINAL")

    /** [text] with this build's name in place of the original one. */
    fun applyTo(text: String): String =
        if (!renamed || ORIGINAL !in text) text else word.replace(text) { it.groupValues[1] + name }
}
