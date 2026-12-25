package com.doghiplayer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/** The app's mark ([AppLogo.painter]) on its own, named for a screen reader. */
@Composable
fun LogoMark(size: Dp, modifier: Modifier = Modifier) {
    Image(AppLogo.painter(), contentDescription = BRAND_NAME, modifier = modifier.size(size).clip(LogoSquircleShape))
}

/** Continuous superellipse clip matching the tile's 1024 unit squircle. */
val LogoSquircleShape: Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply { buildTileSquircle(size.width / VIEWPORT, size.height / VIEWPORT) })
}

/**
 * The tile's squircle in 1024 units: the start point, then eight cubics of three points each, x
 * and y interleaved.
 */
private val TILE_SQUIRCLE = floatArrayOf(
    512f, 0f,
    830f, 0f, 926f, 16f, 968f, 58f,
    1008f, 98f, 1024f, 194f, 1024f, 512f,
    1024f, 830f, 1008f, 926f, 968f, 968f,
    926f, 1008f, 830f, 1024f, 512f, 1024f,
    194f, 1024f, 98f, 1008f, 58f, 968f,
    16f, 926f, 0f, 830f, 0f, 512f,
    0f, 194f, 16f, 98f, 58f, 58f,
    98f, 16f, 194f, 0f, 512f, 0f,
)

private fun Path.buildTileSquircle(sx: Float, sy: Float) {
    reset()
    val t = TILE_SQUIRCLE
    moveTo(t[0] * sx, t[1] * sy)
    for (i in 2 until t.size step 6) {
        cubicTo(t[i] * sx, t[i + 1] * sy, t[i + 2] * sx, t[i + 3] * sy, t[i + 4] * sx, t[i + 5] * sy)
    }
    close()
}

/** The tile's corner as a share of its side, where the mark is clipped to a rounded square. */
const val TILE_CORNER = 0.22f

private const val VIEWPORT = 1024f
