package com.doghiplayer.ui.settings

import androidx.compose.runtime.Composable
import com.doghiplayer.ui.components.TvConfirm
import com.doghiplayer.ui.i18n.LocalStrings
import com.doghiplayer.ui.icons.DoghiIcons

/** A heavy effect waiting to be turned on where the device has it off for speed. */
internal class SpeedAsk(val title: String, val proceed: () -> Unit)

/** Asked once, at the press. Keeping it off has the first focus, and Back keeps it off. */
@Composable
internal fun SpeedAskDialog(ask: SpeedAsk, onClose: () -> Unit) {
    val s = LocalStrings.current
    TvConfirm(
        title = ask.title,
        message = s.settingsSpeedAskBody,
        confirmLabel = s.settingsSpeedAskConfirm,
        cancelLabel = s.settingsSpeedAskKeep,
        destructive = false,
        icon = DoghiIcons.Warning,
        onConfirm = {
            onClose()
            ask.proceed()
        },
        onDismiss = onClose,
    )
}
