package com.doghiplayer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.doghiplayer.data.VersionFacts
import com.doghiplayer.data.VersionInfo

/** This build's version facts (WP-104), read once per composition of the caller. */
@Composable
fun rememberVersionInfo(): VersionInfo {
    val context = LocalContext.current
    return remember(context) { VersionFacts.info(context) }
}
