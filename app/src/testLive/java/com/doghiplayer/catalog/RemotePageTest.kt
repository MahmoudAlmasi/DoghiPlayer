package com.doghiplayer.catalog

import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.doghiplayer.ui.theme.Motion
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A press of the remote moves a page of the catalog, and a row of it, in one step: no slide, frame by frame. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-mdpi")
class RemotePageTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val sizes = CatalogSizes(tv = true, wide = true, side = 48.dp, poster = 144.dp, still = 240.dp, gap = 16.dp, hero = 400.dp)
    private lateinit var page: LazyListState
    private val row = LazyListState()
    private lateinit var focus: FocusManager
    private val play = FocusRequester()

    @After
    fun tearDown() {
        Motion.television = false
    }

    private fun open(rtl: Boolean = false) {
        Motion.television = true
        page = pageListState()
        rule.setContent {
            focus = LocalFocusManager.current
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) { RemotePage(page, tv = true) { walked ->
                LazyColumn(state = page, modifier = walked.fillMaxSize()) {
                    item(key = "hero") {
                        Box(Modifier.pageRow(Stand.Head).fillMaxWidth().height(400.dp)) {
                            Box(Modifier.padding(start = 48.dp, top = 334.dp).focusRequester(play).size(132.dp, 48.dp).focusable())
                        }
                    }
                    items(12) { at ->
                        Column(Modifier.pageRow().fillMaxWidth()) {
                            Box(Modifier.height(50.dp))
                            CatalogRow(sizes, state = if (at == 0) row else remember { LazyListState() }) {
                                items(20) { Box(Modifier.size(144.dp, 264.dp).focusable()) }
                            }
                        }
                    }
                }
            } }
        }
        rule.runOnIdle { play.requestFocus() }
        rule.waitForIdle()
    }

    /** Where [state] stood on each of the thirty frames after a move of the remote. */
    private fun frames(state: LazyListState, way: FocusDirection): List<Int> {
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { assertTrue("the remote moved", focus.moveFocus(way)) }
        val at = List(30) {
            rule.mainClock.advanceTimeByFrame()
            place(state)
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        note("$way: $at")
        return at
    }

    private fun place(state: LazyListState) = state.firstVisibleItemIndex * 10_000 + state.firstVisibleItemScrollOffset

    private fun note(line: String) {
        File("../build/device-test/review/doghi-steps.txt").absoluteFile.also { it.parentFile?.mkdirs() }.appendText(line + "\n")
    }

    private fun steps(at: List<Int>) = at.distinct().size

    @Test
    fun `down, down and up again each take one step`() {
        open()
        assertEquals("the banner is whole", 0, place(page))
        val down = frames(page, FocusDirection.Down)
        assertEquals("the first row stands under the top", 395, down.last())
        assertTrue("one step: $down", steps(down) <= 2)
        val next = frames(page, FocusDirection.Down)
        assertTrue("one step: $next", steps(next) <= 2)
        frames(page, FocusDirection.Up)
        val top = frames(page, FocusDirection.Up)
        assertEquals("the banner is whole again", 0, top.last())
        assertTrue("one step: $top", steps(top) <= 2)
    }

    @Test
    fun `along a row, past its edge, is one step`() {
        open()
        frames(page, FocusDirection.Down)
        repeat(4) { frames(row, FocusDirection.Right) }
        val past = frames(row, FocusDirection.Right)
        assertTrue("moved: $past", past.last() > 0)
        assertTrue("one step: $past", steps(past) <= 2)
        assertEquals("the page stays", 395, place(page))
    }

    @Test
    fun `a row read from right to left moves the other way, in one step too`() {
        open(rtl = true)
        frames(page, FocusDirection.Down)
        repeat(4) { frames(row, FocusDirection.Left) }
        val past = frames(row, FocusDirection.Left)
        assertTrue("moved: $past", past.last() > 0)
        assertTrue("one step: $past", steps(past) <= 2)
    }
}
