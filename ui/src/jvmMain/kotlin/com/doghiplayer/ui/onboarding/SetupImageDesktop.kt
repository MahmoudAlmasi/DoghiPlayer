package com.doghiplayer.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.doghiplayer.data.decodeImage
import com.doghiplayer.ui.theme.LocalDarkTheme

/** The picture of a setup answer off Android, where the tests run: a WebP on the classpath, `onboarding/<name>`. */
@Composable
internal fun SetupShot(choice: SetupChoice, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    val image = remember(choice, dark) { load(choice, dark) } ?: return
    Image(
        bitmap = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

/** The file name of an answer's picture, for the fixture that writes it and the setup that reads it. */
fun setupImageName(choice: SetupChoice, dark: Boolean): String? {
    val shot = when (choice) {
        SetupChoice.PostersOn -> "posters-on"
        SetupChoice.PostersOff -> "posters-off"
        SetupChoice.FullQuality -> "performance-full"
        SetupChoice.Lighter -> "performance-lighter"
        SetupChoice.KeepWhilePlaying, SetupChoice.LowStorage, SetupChoice.SaveData, SetupChoice.NoLimits,
        SetupChoice.ApplyRecommended, SetupChoice.NotNow -> return null
    }
    return "$shot-${if (dark) "dark" else "light"}.webp"
}

private fun load(choice: SetupChoice, dark: Boolean): ImageBitmap? {
    val name = setupImageName(choice, dark) ?: return null
    val bytes = SetupChoice::class.java.getResourceAsStream("/onboarding/$name")?.use { it.readBytes() } ?: return null
    return decodeImage(bytes)
}

/** The tour is words alone here: it has no pictures off Android. */
@Composable
internal fun TourShot(page: TourPage, modifier: Modifier = Modifier) = Unit

/** The size of a tour page's picture, for laying out the badges over it; null when it has none. */
@Composable
internal fun tourShotSize(page: TourPage): androidx.compose.ui.geometry.Size? = null
