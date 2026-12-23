package com.tmplayer.i18n

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BrandTest {
    @AfterTest
    fun restore() {
        Brand.name = Brand.ORIGINAL
    }

    @Test
    fun `the original name leaves text alone`() {
        assertEquals("About TMPlayer", Brand.applyTo("About TMPlayer"))
    }

    @Test
    fun `another name replaces every mention but not a folder`() {
        Brand.name = "DoghiPlayer"
        assertEquals("DoghiPlayer: DoghiPlayer's key", Brand.applyTo("TMPlayer: TMPlayer's key"))
        assertEquals("Saved to Movies/TMPlayer", Brand.applyTo("Saved to Movies/TMPlayer"))
        assertEquals("tmplayer.org", Brand.applyTo("tmplayer.org"))
    }
}
