package com.tmplayer

import androidx.compose.ui.res.painterResource
import com.tmplayer.ui.components.AppLogo

/** The DoghiPlayer build's mark (-PtmBrand=doghi): the dog, wherever the app draws its own tile. */
object BuildMark {
    fun install() {
        AppLogo.picture = { painterResource(R.drawable.doghi_mark) }
    }
}
