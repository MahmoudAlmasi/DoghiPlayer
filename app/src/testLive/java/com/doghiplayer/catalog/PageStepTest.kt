package com.doghiplayer.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a page of the catalog stands as the remote moves: a screen 540 high, rows of 340, a banner of 400. */
class PageStepTest {

    private fun step(stand: Stand, top: Float, height: Float, offset: Float, size: Float) =
        pageStep(stand, top, height, offset, size, screen = 540f, line = 5f, margin = 27f)

    @Test
    fun `the banner stands whole, whichever of its buttons has the remote`() {
        assertEquals(0f, step(Stand.Head, top = 0f, height = 400f, offset = 334f, size = 48f), 0f)
        assertEquals(0f, step(Stand.Head, top = 0f, height = 400f, offset = 27f, size = 48f), 0f)
        // Reached from below, it comes back down to its top.
        assertEquals(-150f, step(Stand.Head, top = -150f, height = 400f, offset = 184f, size = 48f), 0f)
    }

    @Test
    fun `a row cut off comes to the line, and one in sight stays`() {
        assertEquals(395f, step(Stand.Row, top = 400f, height = 340f, offset = 460f, size = 260f), 0f)
        assertEquals(-205f, step(Stand.Row, top = -200f, height = 340f, offset = -140f, size = 260f), 0f)
        assertEquals(0f, step(Stand.Row, top = 5f, height = 340f, offset = 65f, size = 260f), 0f)
        assertEquals(0f, step(Stand.Row, top = 345f, height = 80f, offset = 361f, size = 48f), 0f)
        assertEquals(0f, step(Stand.Row, top = 200f, height = 340f, offset = 260f, size = 260f), 0f)
    }

    @Test
    fun `a card of a grid comes into sight and no further`() {
        assertEquals(0f, step(Stand.Card, top = 27f, height = 264f, offset = 27f, size = 264f), 0f)
        assertEquals(47f, step(Stand.Card, top = 296f, height = 264f, offset = 296f, size = 264f), 0f)
        assertEquals(-127f, step(Stand.Card, top = -100f, height = 264f, offset = -100f, size = 264f), 0f)
    }

    @Test
    fun `a row moves by the card past its edge, either way`() {
        assertEquals(0f, edgeStep(48f, 144f, long = 960f, margin = 48f), 0f)
        assertEquals(80f, edgeStep(848f, 144f, long = 960f, margin = 48f), 0f)
        assertEquals(-112f, edgeStep(-64f, 144f, long = 960f, margin = 48f), 0f)
    }

    @Test
    fun `the focused thing is never left off the screen`() {
        // A head taller than the screen, its last button below the edge.
        assertEquals(108f, step(Stand.Head, top = 0f, height = 900f, offset = 600f, size = 48f), 0f)
        // And a row as tall, reached from below at its foot.
        assertEquals(5f, step(Stand.Row, top = -355f, height = 900f, offset = 505f, size = 40f), 0f)
    }
}
