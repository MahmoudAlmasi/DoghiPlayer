package com.doghiplayer.ui.components

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the speech service is asked, and what is taken from its answer. */
@RunWith(RobolectricTestRunner::class)
class VoiceSearchTest {

    private fun answer(vararg said: String?) = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, ArrayList(said.toList()))

    @Test
    fun `it listens in the language asked for, or the device's own`() {
        assertEquals("fa-IR", speechIntent("?", "fa-IR").getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(speechIntent("?").hasExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }

    @Test
    fun `every guess is kept in its order and nothing else is`() {
        assertEquals(listOf("پخش کن", "پخش"), heardIn(Activity.RESULT_OK, answer("پخش کن", " ", "پخش")))
        assertNull(heardIn(Activity.RESULT_CANCELED, answer("پخش کن")))
        assertNull(heardIn(Activity.RESULT_OK, null))
        assertNull(heardIn(Activity.RESULT_OK, Intent()))
        assertNull(heardIn(Activity.RESULT_OK, answer("", null)))
        assertNull(heardIn(Activity.RESULT_OK, Intent().putExtra(RecognizerIntent.EXTRA_RESULTS, 7)))
    }
}
