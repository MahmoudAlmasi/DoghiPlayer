package com.doghiplayer.demo

import android.content.Context
import com.doghiplayer.i18n.L
import com.doghiplayer.ui.components.showMessage

/**
 * The demo's answer to Play or Download on a video that is not one of the three samples (CP35):
 * one short line in the app's message strip, which never takes the remote, so focus stays on what
 * was pressed.
 */
internal fun showBrowseOnlyNote(context: Context) = showMessage(context, L.demoBrowseOnly, byPress = true)
