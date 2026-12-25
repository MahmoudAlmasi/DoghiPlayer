package com.doghiplayer

import androidx.compose.ui.res.painterResource
import com.doghiplayer.ui.components.AppLogo

/** The app's mark: the photo its launcher icon is made of, wherever the app draws its own tile. */
object BuildMark {
    fun install() {
        AppLogo.picture = { painterResource(R.drawable.doghi_mark) }
    }
}
