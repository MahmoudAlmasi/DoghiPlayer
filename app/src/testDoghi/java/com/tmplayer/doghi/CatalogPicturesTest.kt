package com.tmplayer.doghi

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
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
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * The catalog's pages drawn with the live catalog, on a television and a phone. It needs the
 * network, so it runs only when the APK workflow is started with "pictures" on. The pictures go to
 * `build/device-test/review/doghi-<device>-<page>.jpg`.
 */
@OptIn(ExperimentalTestApi::class)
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
                    CatalogScreen(settings, listOf(started), emptyList(), { _, _ -> }, {}, {}, {}, {})
                }
            }
        }
        if (tv) remoteInHand()
        settle("home") { model.home is Load.Ready && model.facets.genres.isNotEmpty() }
        rule.runOnUiThread { (model.home as Load.Ready).value.recent.take(4).forEach { if (!model.inMyList(it)) model.toggleMyList(it) } }
        picture(device, "home")
        if (tv) {
            // Down the page the way a viewer goes: the remote itself.
            repeat(3) { press(Key.DirectionDown) }
        } else {
            rule.runOnUiThread { model.homeScroll.requestScrollToItem(3) }
        }
        settle("rows") { true }
        picture(device, "rows")
        if (tv) {
            repeat(5) { press(Key.DirectionDown) }
        } else {
            rule.runOnUiThread { model.homeScroll.requestScrollToItem(7) }
        }
        settle("years") { model.yearRows.isNotEmpty() }
        picture(device, "years")
        if (tv) {
            repeat(4) { press(Key.DirectionDown) }
        } else {
            rule.runOnUiThread { model.homeScroll.requestScrollToItem(11) }
        }
        settle("genres") { model.genreRows.isNotEmpty() }
        picture(device, "genres")
        rule.runOnUiThread { model.openMyList() }
        settle("list") { model.page == CatalogPage.MyList }
        picture(device, "list")
        val genre = model.facets.genres.first()
        rule.runOnUiThread { model.openBrowse(MovieFilter(genre = genre, decade = "1990s"), null) }
        settle("browse") { model.results is Load.Ready }
        picture(device, "browse")
        rule.runOnUiThread { model.openFilm((model.home as Load.Ready).value.hero.first { it.logo != null }, null) }
        settle("film") { model.films.values.any { it is Load.Ready } }
        picture(device, "film")
        rule.runOnUiThread {
            model.toggleSeen((model.films.values.first { it is Load.Ready } as Load.Ready).value.movie)
            repeat(3) { model.back() }
        }
        rule.waitForIdle()
        assertTrue("back on Home", model.page == CatalogPage.Home)
    }

    /** Out of touch mode with the window in front, so the remote's focus works as on a television. */
    private fun remoteInHand() {
        val root = rule.activity.window.decorView.parent
        val flag = Boolean::class.javaPrimitiveType
        ReflectionHelpers.callInstanceMethod<Any>(root, "ensureTouchMode", ClassParameter.from(flag, false))
        ReflectionHelpers.callInstanceMethod<Any>(root, "windowFocusChanged", ClassParameter.from(flag, true))
        rule.waitForIdle()
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
        Thread.sleep(300)
        rule.waitForIdle()
    }

    /** Waits for the catalog, then gives the pictures time to come and be drawn. */
    private fun settle(what: String, ready: () -> Boolean) {
        // A scroll asked for just now is laid out first: only then do the rows it shows ask for their films.
        rule.waitForIdle()
        try {
            rule.waitUntil(60_000L) { ready() }
        } catch (e: ComposeTimeoutException) {
            layout("stuck", what)
            val seen = model.homeScroll.layoutInfo.visibleItemsInfo.map { it.key }
            val said = "$what: showing $seen of ${model.homeScroll.layoutInfo.totalItemsCount}, genres ${model.facets.genres.size}, " +
                "genre rows ${model.genreRows.keys}, year rows ${model.yearRows.keys}, scrolling ${model.homeScroll.isScrollInProgress}"
            file("doghi-stuck-$what.txt").appendText("\n$said")
            throw AssertionError(said, e)
        }
        repeat(20) {
            Thread.sleep(250)
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
        }
    }

    private fun picture(device: String, page: String) {
        layout(device, page)
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        file("doghi-$device-$page.jpg").outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    /** Where every text on the page stands, and which one the remote is on, as plain lines. */
    private fun layout(device: String, page: String) {
        val lines = rule.onAllNodes(SemanticsMatcher("all") { true }).fetchSemanticsNodes().mapNotNull { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" | ") { it.text }
                ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" | ")
                ?: return@mapNotNull null
            val box = node.boundsInRoot
            val focused = if (node.config.getOrNull(SemanticsProperties.Focused) == true) "FOCUS " else ""
            "${box.left.toInt()},${box.top.toInt()} ${box.width.toInt()}x${box.height.toInt()} $focused${text.take(70)}"
        }
        file("doghi-$device-$page.txt").writeText(lines.joinToString("\n"))
    }

    private fun file(name: String): File =
        File("../build/device-test/review/$name").absoluteFile.also { it.parentFile?.mkdirs() }

    @Test
    @Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-night-mdpi")
    fun television() = walk("tv", tv = true, language = "de")

    @Test
    @Config(sdk = [35], qualifiers = "w393dp-h852dp-port-night-xhdpi")
    fun phone() = walk("phone", tv = false, language = "en")

    @Test
    @Config(sdk = [35], qualifiers = "sw800dp-w800dp-h1280dp-port-night-mdpi")
    fun tablet() = walk("tablet", tv = false, language = "de")

    @Test
    @Config(sdk = [35], qualifiers = "w393dp-h852dp-port-night-mdpi")
    fun phoneInPersian() = walk("phone-fa", tv = false, language = "fa")
}
