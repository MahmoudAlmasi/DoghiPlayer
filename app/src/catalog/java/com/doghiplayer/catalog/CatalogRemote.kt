package com.doghiplayer.catalog

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView as bringNodeIntoView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.doghiplayer.ui.components.dropStaleArrowRepeats
import com.doghiplayer.ui.theme.Motion
import com.doghiplayer.ui.theme.Tv
import kotlin.math.abs

// How the catalog moves under a remote. A television's own rule slides every focused card to one place: each
// press is then a dozen frames of 20 to 130 ms on a 1 GB stick, and the banner lost its top each time Play
// took the remote. Here a page and a row move only when they must, and in one step: scrolled by hand, because a
// rule of one's own (BringIntoViewSpec) is slid to as well, whatever animation it names (RemotePageTest).

/** A row the remote or a finger walks: on a television it moves by the card that is past its edge. */
@Composable
fun CatalogRow(
    sizes: CatalogSizes,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    gap: Dp = sizes.gap,
    content: LazyListScope.() -> Unit,
) {
    OneStep(state, Orientation.Horizontal, margin = sizes.side, tv = sizes.tv, modifier) { walked ->
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = sizes.side, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            modifier = walked.fillMaxWidth().focusRestorer().focusGroup(),
            content = content,
        )
    }
}

/**
 * Round one list whose [content] puts the modifier it is given (with [modifier] before it) on that list: on a
 * television it moves in one step, and only when what takes the remote is nearer than [margin] to its edge.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OneStep(
    scroll: ScrollableState,
    orientation: Orientation,
    margin: Dp,
    tv: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    if (!tv) return content(modifier)
    val reversed = orientation == Orientation.Horizontal && LocalLayoutDirection.current == LayoutDirection.Rtl
    CompositionLocalProvider(LocalBringIntoViewSpec provides Still) {
        content(modifier.then(OneStepElement(scroll, orientation, margin, reversed)))
    }
}

/** A list that leaves its scrolling to [OneStepNode]. */
@OptIn(ExperimentalFoundationApi::class)
private object Still : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

private data class OneStepElement(
    val scroll: ScrollableState,
    val orientation: Orientation,
    val margin: Dp,
    val reversed: Boolean,
) : ModifierNodeElement<OneStepNode>() {
    override fun create() = OneStepNode(this)
    override fun update(node: OneStepNode) {
        node.rule = this
    }
}

private class OneStepNode(var rule: OneStepElement) : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) {
        val child = childIn(this, childCoordinates, boundsProvider) ?: return
        val own = requireLayoutCoordinates().size
        val margin = with(requireDensity()) { rule.margin.toPx() }
        val across = rule.orientation == Orientation.Horizontal
        val step = if (across) edgeStep(child.left, child.width, own.width.toFloat(), margin) else edgeStep(child.top, child.height, own.height.toFloat(), margin)
        if (abs(step) >= 1f) rule.scroll.scroll { scrollBy(if (rule.reversed) -step else step) }
        // The page above still has to show the row.
        bringNodeIntoView { childIn(this, childCoordinates, boundsProvider) }
    }
}

/** What asks to be seen, in the coordinates of [node]; null once either has left the screen. */
private fun childIn(node: Modifier.Node, childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?): Rect? {
    if (!node.isAttached || !childCoordinates.isAttached) return null
    val child = boundsProvider() ?: return null
    return child.translate(node.requireLayoutCoordinates().localPositionOf(childCoordinates, Offset.Zero))
}

/** How far a list this [long] scrolls for something at [offset], [size] long, to stand [margin] from its edges. */
internal fun edgeStep(offset: Float, size: Float, long: Float, margin: Float): Float = when {
    offset < margin -> offset - margin
    offset + size > long - margin -> offset + size - (long - margin)
    else -> 0f
}

/** A page a remote walks: what scrolls, and where it stands on the screen. */
internal class Walked(val scroll: ScrollableState) {
    var frame: LayoutCoordinates? = null
}

private val LocalWalked = compositionLocalOf<Walked?> { null }

/**
 * Round the list of a page, whose [content] puts the modifier it is given on that list. On a television its
 * items then move it by [pageRow]. Off one, nothing changes.
 */
@Composable
fun RemotePage(scroll: ScrollableState, tv: Boolean, content: @Composable (Modifier) -> Unit) {
    if (!tv) return content(Modifier)
    val page = remember(scroll) { Walked(scroll) }
    CompositionLocalProvider(LocalWalked provides page) {
        content(Modifier.dropStaleArrowRepeats().onPlaced { page.frame = it })
    }
}

/** How a part of a page stands once the remote is in it. */
enum class Stand {
    /** The top of a page (the banner, a video's title and buttons): whole, from its first line. */
    Head,

    /** A row with its heading: left alone when it is wholly on screen, else just under the top. */
    Row,

    /** One of many in a grid: in sight, and no further. */
    Card,
}

/** On a part of a page, right at its root: whatever in it takes the remote moves the page by [pageStep]. */
fun Modifier.pageRow(stand: Stand = Stand.Row): Modifier = this then PageRowElement(stand)

private data class PageRowElement(val stand: Stand) : ModifierNodeElement<PageRowNode>() {
    override fun create() = PageRowNode(stand)
    override fun update(node: PageRowNode) {
        node.stand = stand
    }
}

/**
 * Answers the request a focused thing makes to be seen, in place of the list above it. The list would animate
 * towards the place, asking again on every frame, and stop wherever the rule was first content; this scrolls
 * once, before the next frame is drawn.
 */
private class PageRowNode(var stand: Stand) : Modifier.Node(), BringIntoViewModifierNode, CompositionLocalConsumerModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) {
        val page = currentValueOf(LocalWalked)
        if (page == null) {
            bringNodeIntoView { childIn(this, childCoordinates, boundsProvider) }
            return
        }
        val frame = page.frame?.takeIf { it.isAttached } ?: return
        val child = childIn(this, childCoordinates, boundsProvider) ?: return
        val own = requireLayoutCoordinates()
        val top = frame.localPositionOf(own, Offset.Zero).y
        val density = requireDensity()
        val step = pageStep(
            stand = stand,
            top = top,
            height = own.size.height.toFloat(),
            offset = top + child.top,
            size = child.height,
            screen = frame.size.height.toFloat(),
            line = with(density) { ROW_LINE.toPx() },
            margin = with(density) { Tv.SafeV.toPx() },
        )
        if (abs(step) >= 1f) page.scroll.scroll { scrollBy(step) }
    }
}

/**
 * How far a page scrolls for the focused thing at [offset], [size] high, in a part of it that stands at [top],
 * [height] high, on a [screen] this high. A row comes to [line], its heading in sight; a card keeps [margin]
 * from both edges. The focused thing itself is never left off the screen.
 */
internal fun pageStep(
    stand: Stand,
    top: Float,
    height: Float,
    offset: Float,
    size: Float,
    screen: Float,
    line: Float,
    margin: Float,
): Float {
    val wanted = when (stand) {
        Stand.Head -> minOf(top, 0f)
        Stand.Row -> if (top >= -1f && top + height <= screen + 1f) 0f else top - line
        Stand.Card -> 0f
    }
    val edge = if (stand == Stand.Card) margin else 0f
    val at = offset - wanted
    return when {
        at < edge -> offset - edge
        at + size > screen - edge -> offset + size - (screen - edge)
        else -> wanted
    }
}

/** A page's own scroll: a television keeps the next row composed while the remote rests (see AheadState). */
@OptIn(ExperimentalFoundationApi::class)
internal fun pageListState(): LazyListState =
    if (Motion.television) LazyListState(cacheWindow = LazyLayoutCacheWindow(aheadFraction = 0.6f, behindFraction = 0.3f)) else LazyListState()

/** Where a row's part stands from the top of the screen: its heading has a space of its own above it. */
private val ROW_LINE = 5.dp
