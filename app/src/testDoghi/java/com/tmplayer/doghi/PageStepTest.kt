package com.tmplayer.doghi

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a page of the catalog stands as the remote moves: a screen 540 high, rows of 340, a banner of 400. */
class PageStepTest {

    private fun step(places: List<PagePlace>, offset: Float, size: Float) = pageStep(places, offset, size, container = 540f, line = 5f)

    @Test
    fun `the banner stands whole, whichever of its buttons has the remote`() {
        val top = listOf(PagePlace(0, 0f, 400f), PagePlace(1, 400f, 340f))
        assertEquals(0f, step(top, offset = 334f, size = 48f), 0f)
        assertEquals(0f, step(top, offset = 27f, size = 48f), 0f)
        // Reached from below, it comes back down to its top.
        assertEquals(-150f, step(listOf(PagePlace(0, -150f, 400f), PagePlace(1, 250f, 340f)), offset = 184f, size = 48f), 0f)
    }

    @Test
    fun `a row comes to the line once and then stays`() {
        assertEquals(395f, step(listOf(PagePlace(0, 0f, 400f), PagePlace(1, 400f, 340f)), offset = 460f, size = 260f), 0f)
        assertEquals(0f, step(listOf(PagePlace(1, 5f, 340f), PagePlace(2, 345f, 80f)), offset = 65f, size = 260f), 0f)
        // Pills under it, wholly in sight: nothing moves.
        assertEquals(0f, step(listOf(PagePlace(1, 5f, 340f), PagePlace(2, 345f, 80f)), offset = 361f, size = 48f), 0f)
        assertEquals(-205f, step(listOf(PagePlace(3, -200f, 340f), PagePlace(4, 140f, 340f)), offset = -140f, size = 260f), 0f)
    }

    @Test
    fun `the focused thing is never left off the screen`() {
        // A head taller than the screen, its last button below the edge.
        assertEquals(108f, step(listOf(PagePlace(0, 0f, 900f)), offset = 600f, size = 48f), 0f)
        assertEquals(60f, step(emptyList(), offset = 560f, size = 40f), 0f)
        assertEquals(-30f, step(emptyList(), offset = -30f, size = 40f), 0f)
        assertEquals(0f, step(emptyList(), offset = 100f, size = 40f), 0f)
    }
}
