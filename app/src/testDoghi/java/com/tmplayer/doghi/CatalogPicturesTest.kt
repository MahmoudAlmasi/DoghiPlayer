package com.tmplayer.doghi

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.ViewModelProvider
import com.tmplayer.data.FormFactor
import com.tmplayer.data.ResumeRecord
import com.tmplayer.data.SettingsStore
import com.tmplayer.i18n.Brand
import com.tmplayer.i18n.Translator
import com.tmplayer.ui.DrainMainLooperRule
import com.tmplayer.ui.theme.Motion
import com.tmplayer.ui.theme.TMPlayerTheme
import com.tmplayer.ui.theme.Tone
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The catalog's pages drawn with the live catalog, on a television and a phone. It needs the
 * network, so it runs only when the APK workflow is started with "pictures" on. The pictures go to
 * `build/device-test/review/doghi-<device>-<page>.jpg`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CatalogPicturesTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val drain = DrainMainLooperRule()

    private val model get() = ViewModelProvider(rule.activity)[CatalogModel::class.java]

    @After
    fun tearDown() {
        FormFactor.override(false)
        Motion.reduced = false
        Brand.name = Brand.ORIGINAL
        Translator.use("en")
    }

    private fun walk(device: String, tv: Boolean, language: String) {
        FormFactor.override(tv)
        Motion.reduced = true
        Brand.name = "DoghiPlayer"
        com.tmplayer.BuildMark.install()
        Translator.use(language)
        val settings = SettingsStore(RuntimeEnvironment.getApplication())
        val started = ResumeRecord(-1005837574828L, 1L, 1, "The Terminal", "somi2009", 1L, 7726, 2_400_000L, 7_726_000L, 1L)
        rule.setContent {
            TMPlayerTheme {
                Box(Modifier.fillMaxSize().background(Tone.background)) {
                    CatalogScreen(settings, listOf(started), { _, _ -> }, {}, {}, {}, {})
                }
            }
        }
        settle { model.home is Load.Ready }
        picture(device, "home")
        rule.runOnUiThread { model.homeScroll.requestScrollToItem(3) }
        settle { true }
        picture(device, "rows")
        rule.runOnUiThread { model.homeScroll.requestScrollToItem(7) }
        settle { model.genreRows.isNotEmpty() }
        picture(device, "genres")
        val genre = model.facets.genres.first()
        rule.runOnUiThread { model.openBrowse(MovieFilter(genre = genre, decade = "1990s"), null) }
        settle { model.results is Load.Ready }
        picture(device, "browse")
        rule.runOnUiThread { model.openFilm((model.home as Load.Ready).value.hero.first { it.logo != null }, null) }
        settle { model.films.values.any { it is Load.Ready } }
        picture(device, "film")
        rule.runOnUiThread {
            model.back()
            model.back()
        }
        rule.waitForIdle()
        assertTrue("back on Home", model.page == CatalogPage.Home)
    }

    /** Waits for the catalog, then gives the pictures time to come and be drawn. */
    private fun settle(ready: () -> Boolean) {
        rule.waitUntil(60_000L) { ready() }
        repeat(20) {
            Thread.sleep(250)
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
        }
    }

    private fun picture(device: String, page: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val file = File("../build/device-test/review/doghi-$device-$page.jpg").absoluteFile
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        assertTrue("$page written", file.length() > 0)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-night-mdpi")
    fun television() = walk("tv", tv = true, language = "de")

    @Test
    @Config(sdk = [35], qualifiers = "w393dp-h852dp-port-night-xhdpi")
    fun phone() = walk("phone", tv = false, language = "en")

    @Test
    @Config(sdk = [35], qualifiers = "w393dp-h852dp-port-night-mdpi")
    fun phoneInPersian() = walk("phone-fa", tv = false, language = "fa")
}
