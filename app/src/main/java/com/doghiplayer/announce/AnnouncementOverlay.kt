package com.doghiplayer.announce

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.TextDirectionHeuristics
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.doghiplayer.R
import com.doghiplayer.data.Announcement
import com.doghiplayer.data.AnnouncementBoard
import com.doghiplayer.data.AnnouncementRules
import com.doghiplayer.data.FormFactor
import com.doghiplayer.i18n.Translator
import com.doghiplayer.player.PlayerActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Draws [board]'s message over whichever screen of the app is open. The ordinary one is a banner that
 * takes no focus, so the remote goes on doing what it did, and leaves by itself; one that asks for it
 * is a window with OK. Plain views on the window itself, so the player gets it as Home does.
 */
internal class AnnouncementOverlay(
    private val board: AnnouncementBoard,
    private val scope: CoroutineScope = MainScope(),
) : Application.ActivityLifecycleCallbacks {

    private var front: Activity? = null
    private var message: Announcement? = null

    /** How long the banner still has, and when it was put up last: a change of screen does not start it again. */
    private var leftMs = 0L
    private var upSince = 0L
    private var banner: View? = null
    private var timer: Job? = null
    private var window: Dialog? = null

    fun attach(app: Application) {
        app.registerActivityLifecycleCallbacks(this)
        scope.launch {
            board.current.collect { next ->
                takeDown()
                message = next
                leftMs = next?.let { AnnouncementRules.showMs(it.text) } ?: 0L
                putUp()
            }
        }
    }

    private fun putUp() {
        val activity = front ?: return
        val said = message ?: return
        if (activity.isFinishing) return
        if (said.sticky) {
            window = windowFor(activity, said).also { it.show() }
            return
        }
        val root = activity.window.decorView as? ViewGroup ?: return
        banner = bannerFor(activity, said, root)
        upSince = SystemClock.elapsedRealtime()
        timer = scope.launch {
            delay(leftMs)
            board.done(said.messageId)
        }
    }

    private fun takeDown() {
        timer?.cancel()
        timer = null
        banner?.let { view ->
            leftMs = (leftMs - (SystemClock.elapsedRealtime() - upSince)).coerceAtLeast(SHORTEST_MS)
            (view.parent as? ViewGroup)?.removeView(view)
        }
        banner = null
        // Taken off by a change of screen, not by the viewer: its OK is still to come.
        window?.setOnCancelListener(null)
        window?.dismiss()
        window = null
    }

    private fun bannerFor(activity: Activity, said: Announcement, root: ViewGroup): View {
        val tv = FormFactor.isTv(activity)
        val card = cardFor(activity, said, tv, ok = null)
        val inPlayer = activity is PlayerActivity
        val bars = ViewCompat.getRootWindowInsets(root)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        // Away from the subtitles in the player, and from the bar along the top on every other screen.
        val edge = activity.dp(if (tv) 30 else if (inPlayer) 12 else 88)
        val side = activity.dp(if (tv) 48 else 12)
        val place = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, (if (inPlayer) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = side + (bars?.left ?: 0)
            rightMargin = side + (bars?.right ?: 0)
            topMargin = if (inPlayer) edge + (bars?.top ?: 0) else 0
            bottomMargin = if (inPlayer) 0 else edge + (bars?.bottom ?: 0)
        }
        // A finger closes it; a remote never lands on it.
        if (!tv) card.setOnClickListener { board.done(said.messageId) }
        card.isFocusable = false
        ViewCompat.setAccessibilityLiveRegion(card, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
        card.alpha = 0f
        root.addView(card, place)
        card.animate().alpha(1f).setDuration(FADE_MS).start()
        return card
    }

    private fun windowFor(activity: Activity, said: Announcement): Dialog {
        val tv = FormFactor.isTv(activity)
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        val opened = SystemClock.elapsedRealtime()
        val ok = okFor(activity, tv).apply {
            // A press meant for the screen that was there a moment ago does not answer the message.
            setOnClickListener { if (SystemClock.elapsedRealtime() - opened > STRAY_PRESS_MS) board.done(said.messageId) }
        }
        val scrim = FrameLayout(activity).apply { setBackgroundColor(Color.argb(150, 0, 0, 0)) }
        val side = activity.dp(if (tv) 48 else 16)
        scrim.addView(
            cardFor(activity, said, tv, ok),
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER).apply { setMargins(side, side, side, side) },
        )
        dialog.setContentView(scrim)
        dialog.setCanceledOnTouchOutside(false)
        // Back answers it as OK does.
        dialog.setOnCancelListener { board.done(said.messageId) }
        dialog.setOnShowListener { ok.requestFocus() }
        return dialog
    }

    private fun cardFor(context: Context, said: Announcement, tv: Boolean, ok: View?): LinearLayout {
        val words = AnnouncementWords.of(Translator.messages.tag)
        val rtl = TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(said.text, 0, said.text.length)
        val pad = context.dp(if (tv) 22 else 14)
        val lines = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // As wide as it is: filling the column, it was cut to the width of a short message.
            addView(line(context, words.title, if (tv) 15f else 13f, ACCENT, bold = true), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(line(context, said.text, if (tv) 22f else 16f, Color.WHITE, bold = false), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(4) })
            ok?.let {
                addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    topMargin = context.dp(18)
                    gravity = Gravity.END
                })
            }
        }
        val side = context.dp(if (tv) 56 else 40)
        val mark = ImageView(context).apply {
            setImageResource(R.drawable.doghi_mark)
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, view.width * 0.24f)
            }
            clipToOutline = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(CARD)
                cornerRadius = context.dp(20).toFloat()
                setStroke(context.dp(1), EDGE)
            }
            elevation = context.dp(8).toFloat()
            addView(mark, LinearLayout.LayoutParams(side, side))
            // As wide as its words, never wider than a line that is easy to read across a room.
            addView(
                object : FrameLayout(context) {
                    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                        val most = minOf(context.dp(if (tv) 640 else 460), MeasureSpec.getSize(widthMeasureSpec))
                        super.onMeasure(MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST), heightMeasureSpec)
                    }
                }.apply { addView(lines) },
                LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = context.dp(if (tv) 18 else 12) },
            )
        }
    }

    private fun line(context: Context, text: String, sp: Float, colour: Int, bold: Boolean) = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(colour)
        setLineSpacing(0f, 1.2f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG
    }

    private fun okFor(context: Context, tv: Boolean) = TextView(context).apply {
        text = AnnouncementWords.of(Translator.messages.tag).ok
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tv) 20f else 16f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        minWidth = context.dp(if (tv) 140 else 96)
        setPadding(context.dp(24), context.dp(12), context.dp(24), context.dp(12))
        isFocusable = true
        isClickable = true
        isFocusedByDefaultCompat()
        fun pill(colour: Int) = GradientDrawable().apply {
            setColor(colour)
            cornerRadius = context.dp(28).toFloat()
        }
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), pill(Color.WHITE))
            addState(intArrayOf(android.R.attr.state_pressed), pill(Color.WHITE))
            addState(intArrayOf(), pill(ACCENT))
        }
        setTextColor(
            ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                intArrayOf(CARD_SOLID, CARD_SOLID, CARD_SOLID),
            ),
        )
    }

    private fun View.isFocusedByDefaultCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 26) isFocusedByDefault = true
    }

    private fun Context.dp(value: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onActivityResumed(activity: Activity) {
        if (front === activity) return
        takeDown()
        front = activity
        putUp()
    }

    override fun onActivityPaused(activity: Activity) {
        if (front !== activity) return
        takeDown()
        front = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    private companion object {
        const val FADE_MS = 200L
        const val STRAY_PRESS_MS = 600L

        /** What a banner moved to another screen still gets, however little it had left. */
        const val SHORTEST_MS = 3_000L

        val ACCENT = Color.rgb(0x4F, 0xC1, 0xFF)
        val CARD = Color.argb(0xF2, 0x14, 0x18, 0x1E)
        val CARD_SOLID = Color.rgb(0x14, 0x18, 0x1E)
        val EDGE = Color.argb(0x33, 0xFF, 0xFF, 0xFF)
    }
}
