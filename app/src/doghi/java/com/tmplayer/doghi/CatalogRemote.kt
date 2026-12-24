package com.tmplayer.doghi

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tmplayer.ui.components.dropStaleArrowRepeats
import com.tmplayer.ui.components.EdgeStep
import com.tmplayer.ui.theme.Motion

// How the catalog moves under a remote. A television's own rule slides every focused card to one place: each
// press is then a dozen frames of 20 to 130 ms on a 1 GB stick, and the banner lost its top each time Play
// took the remote. Here a page and a row move only when they must, and at once, as the app's own Home does.

/** A row the remote or a finger walks: on a television it moves by the card that is past its edge, in one step. */
@Composable
fun CatalogRow(
    sizes: CatalogSizes,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    gap: Dp = sizes.gap,
    content: LazyListScope.() -> Unit,
) {
    EdgeStep(start = sizes.side, end = sizes.side, enabled = sizes.tv) {
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = sizes.side, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            modifier = modifier.then(if (sizes.tv) Modifier.dropStaleArrowRepeats() else Modifier).fillMaxWidth().focusRestorer().focusGroup(),
            content = content,
        )
    }
}

/** Round the list of a page: see [pageStep]. Off a television nothing changes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RemotePage(list: LazyListState, tv: Boolean, content: @Composable () -> Unit) {
    if (!tv) return content()
    val line = with(LocalDensity.current) { ROW_LINE.toPx() }
    val spec = remember(list, line) {
        object : BringIntoViewSpec {
            @Deprecated("Matches the interface; the snap is the point.")
            override val scrollAnimationSpec: AnimationSpec<Float> = snap()

            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val info = list.layoutInfo
                val places = info.visibleItemsInfo.map { PagePlace(it.index, (it.offset - info.viewportStartOffset).toFloat(), it.size.toFloat()) }
                return pageStep(places, offset, size, containerSize, line)
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/** Where one item of a page stands: its number, its top from the screen's, its height. */
internal class PagePlace(val index: Int, val top: Float, val height: Float)

/**
 * How far a page scrolls for the focused thing at [offset], [size] high. The head of the page (its first
 * item: the banner, a video's title and buttons) stands whole at the top. A row already whole on screen stays
 * where it is; another comes to [line], its heading in sight. What is in no item is brought in by its edge.
 */
internal fun pageStep(places: List<PagePlace>, offset: Float, size: Float, container: Float, line: Float): Float {
    val item = places.firstOrNull { offset >= it.top - 1f && offset + size <= it.top + it.height + 1f }
    val wanted = when {
        item == null -> 0f
        item.index == 0 -> minOf(item.top, 0f)
        item.top >= 0f && item.top + item.height <= container -> 0f
        else -> item.top - line
    }
    // Never past the focused thing itself, in an item taller than the screen.
    val at = offset - wanted
    return when {
        at < 0f -> offset
        at + size > container -> offset + size - container
        else -> wanted
    }
}

/** The page's own scroll: a television keeps the next row composed while the remote rests (see AheadState). */
@OptIn(ExperimentalFoundationApi::class)
internal fun pageListState(): LazyListState =
    if (Motion.television) LazyListState(cacheWindow = LazyLayoutCacheWindow(aheadFraction = 0.6f, behindFraction = 0.3f)) else LazyListState()

/** Where a row's item stands from the top of the screen: its heading has a space of its own above it. */
private val ROW_LINE = 5.dp
