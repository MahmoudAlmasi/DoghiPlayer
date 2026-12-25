package com.doghiplayer.announce

import android.app.Activity
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import com.doghiplayer.data.Announcement
import com.doghiplayer.data.AnnouncementBoard
import com.doghiplayer.data.AnnouncementRules
import com.doghiplayer.data.FormFactor
import com.doghiplayer.data.SeenAnnouncements
import com.doghiplayer.i18n.Translator
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** The message over whatever screen is open: seen, never in the remote's way, gone by itself or with OK. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AnnouncementOverlayTest {

    private class Seen : SeenAnnouncements {
        val ids = HashSet<Long>()
        override fun has(messageId: Long) = messageId in ids
        override fun add(messageId: Long) { ids.add(messageId) }
    }

    private val seen = Seen()
    private val board = AnnouncementBoard(seen)
    private lateinit var screen: ActivityController<ComponentActivity>

    @Before
    fun setUp() {
        FormFactor.override(true)
        Translator.use("en")
        AnnouncementOverlay(board).attach(ApplicationProvider.getApplicationContext())
        screen = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        settle()
    }

    @After
    fun tearDown() {
        FormFactor.override(false)
        Translator.use("en")
    }

    private fun settle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun post(id: Long, text: String, sticky: Boolean = false) = Announcement(id, id, text, sticky)

    private fun textIn(root: View?, text: String): TextView? = when {
        root is TextView && root.text.toString() == text -> root
        root is ViewGroup -> (0 until root.childCount).firstNotNullOfOrNull { textIn(root.getChildAt(it), text) }
        else -> null
    }

    private fun onScreen(activity: Activity, text: String) = textIn(activity.window.decorView, text) != null

    @Test
    fun aBannerIsShownTakesNoFocusAndLeavesByItself() {
        val focused = View(screen.get()).apply { isFocusable = true; isFocusableInTouchMode = true }
        screen.get().setContentView(focused)
        focused.requestFocus()
        board.said(post(1, "Back at nine"))
        settle()
        assertTrue(onScreen(screen.get(), "Back at nine"))
        assertTrue("the words around it", onScreen(screen.get(), "A message from DoghiPlayer"))
        assertTrue("the remote stays where it was", focused.isFocused)
        val card = textIn(screen.get().window.decorView, "Back at nine")
        assertFalse(card!!.isFocusable)
        settle(AnnouncementRules.MIN_SHOW_MS / 2)
        assertTrue("still there half way", onScreen(screen.get(), "Back at nine"))
        settle(AnnouncementRules.MAX_SHOW_MS)
        assertFalse("gone", onScreen(screen.get(), "Back at nine"))
        assertEquals(setOf(1L), seen.ids)
    }

    @Test
    fun itFollowsTheViewerToAnotherScreen() {
        board.said(post(1, "Back at nine"))
        settle()
        val first = screen.get()
        screen.pause()
        settle()
        assertFalse("left behind on the first", onScreen(first, "Back at nine"))
        assertTrue("not counted as shown", seen.ids.isEmpty())
        val second = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        settle()
        assertTrue(onScreen(second, "Back at nine"))
        settle(AnnouncementRules.MAX_SHOW_MS)
        assertEquals(setOf(1L), seen.ids)
    }

    @Test
    fun aDeletedPostLeavesAtOnceAndAnEditedOneChanges() {
        board.said(post(1, "Bakc at nine"))
        settle()
        board.said(post(1, "Back at nine"))
        settle()
        assertFalse(onScreen(screen.get(), "Bakc at nine"))
        assertTrue(onScreen(screen.get(), "Back at nine"))
        board.gone(setOf(1))
        settle()
        assertFalse(onScreen(screen.get(), "Back at nine"))
    }

    @Test
    fun aMessageThatAsksForItStaysUntilOk() {
        board.said(post(1, "Please update today", sticky = true))
        settle()
        val window = ShadowDialog.getLatestDialog()
        assertNotNull(window)
        assertTrue(window.isShowing)
        settle(10 * AnnouncementRules.MAX_SHOW_MS)
        assertTrue("it does not leave by itself", window.isShowing)
        val ok = textIn(window.window?.decorView, "OK")!!
        assertTrue("the remote can reach it", ok.isFocusable)
        ok.performClick()
        settle()
        assertFalse(window.isShowing)
        assertEquals(setOf(1L), seen.ids)
        assertNull(board.current.value)
    }

    @Test
    fun aPressMeantForTheScreenBeforeDoesNotAnswerIt() {
        board.said(post(1, "Please update today", sticky = true))
        settle()
        val window = ShadowDialog.getLatestDialog()
        textIn(window.window?.decorView, "OK")!!.performClick()
        settle()
        assertTrue("a stray press in the first moment", window.isShowing)
        settle(1_000)
        window.onBackPressed()
        settle()
        assertFalse("Back answers it", window.isShowing)
        assertEquals(setOf(1L), seen.ids)
    }

    @Test
    fun aWindowTakenAwayByAnotherScreenComesBack() {
        board.said(post(1, "Please update today", sticky = true))
        settle()
        screen.pause()
        settle()
        assertTrue("not answered", seen.ids.isEmpty())
        screen.resume()
        settle()
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        assertEquals(1L, board.current.value?.messageId)
    }

    @Test
    fun persianReadsFromTheRight() {
        Translator.use("fa")
        board.said(post(1, "سلام، ساعت ۹ برمی‌گردیم"))
        settle()
        val text = textIn(screen.get().window.decorView, "سلام، ساعت ۹ برمی‌گردیم")!!
        var card: View = text
        while (card.parent !== screen.get().window.decorView) card = card.parent as View
        assertEquals(View.LAYOUT_DIRECTION_RTL, card.layoutDirection)
        assertTrue(onScreen(screen.get(), "پیام دوقی پلیر"))
    }

    @Test
    fun whatWasShownIsRememberedOnTheDevice() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val kept = SeenOnDevice(context)
        (1L..150L).forEach(kept::add)
        val again = SeenOnDevice(context)
        assertTrue(again.has(150))
        assertFalse("only the newest are kept", again.has(1))
    }

    @Test
    fun aKeyIsNotSwallowedByTheBanner() {
        var heard = 0
        val focused = View(screen.get()).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, _, event -> if (event.action == KeyEvent.ACTION_DOWN) heard++; true }
        }
        screen.get().setContentView(focused)
        focused.requestFocus()
        board.said(post(1, "Back at nine"))
        settle()
        screen.get().window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(1, heard)
    }
}
