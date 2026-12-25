package com.doghiplayer.player

import android.os.Looper
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.fragment.app.FragmentActivity
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.doghiplayer.R
import com.doghiplayer.data.FormFactor
import com.doghiplayer.data.MediaItem
import com.doghiplayer.i18n.L
import com.doghiplayer.online.OnlineSubtitles
import com.doghiplayer.online.OnlineSubtitlesStore
import com.doghiplayer.online.SubtitleCache
import com.doghiplayer.online.SubtitleTarget
import com.doghiplayer.ui.DrainMainLooperRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.Duration

/**
 * The second subtitle and the other voice in the real [TrackPickerFragment]: reached and pressed by
 * remote on a television, and there on a tablet too, where the timing and the look are controls
 * and only the lines beside the tracks are drawn as lines.
 */
@OptIn(ExperimentalTestApi::class, UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-night-xhdpi")
class TwoSubtitlePickerTest {

    @get:Rule
    val drain = DrainMainLooperRule()

    @get:Rule
    val rule = createEmptyComposeRule()

    @After
    fun tearDown() {
        FormFactor.override(false)
        OnlineSubtitles.current = null
    }

    class Host : FragmentActivity(), TrackPickerHost {
        var chosen: OtherVoice? = null
        private val stand = StandIn()
        private val files = SubtitleFiles(this, { null }, { })
        private val dubbed = MediaItem(-100L, 7L, 7, "Some.Video.720p.Dubbed.mkv", 1, 1, "video/x-matroska", 0, null, 0, fileName = "Some.Video.720p.Dubbed.mkv")

        override val player: Player get() = stand
        override val twoSubtitles = TwoSubtitleControl(this, { throw IllegalStateException("nothing is fetched here") }, { stand }, files, { null }, { true }, { }, { })
        override val subtitleDub = SubtitleDub(this, { throw IllegalStateException("not started here") }, { stand }, { null }, { false }, { _, _ -> 0 }, { true }, { false }, { }, { }, { }, NoVoice)
        override fun syncDelaysNow() = SyncDelays()
        override fun stepDelay(trackType: Int, direction: Int) = Unit
        override fun subtitleStyleNow() = SubtitleStyle()
        override fun changeSubtitleStyle(style: SubtitleStyle) = Unit
        override suspend fun onlineTarget(): SubtitleTarget? = null
        override fun attachOnlineSubtitle(file: File, label: String) = Unit
        override fun otherVoices() = listOf(OtherVoice(dubbed, persian = true))
        override fun playVoice(voice: OtherVoice) {
            chosen = voice
        }
    }

    private object NoVoice : SpokenVoiceSource {
        override fun megabytes(context: android.content.Context) = 134
        override fun usable(context: android.content.Context) = true
        override fun ready(context: android.content.Context) = false
        override suspend fun fetch(context: android.content.Context, progress: (Int) -> Unit) = false
        override fun open(context: android.content.Context): SpokenVoice? = null
    }

    private class StandIn : SimpleBasePlayer(Looper.getMainLooper()) {
        private var params = TrackSelectionParameters.DEFAULT
        private val group = TrackGroup(
            "sound",
            Format.Builder().setId("a").setSampleMimeType(MimeTypes.AUDIO_AAC).setLanguage("en").build(),
        )

        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setTrackSelectionParameters(params)
            .setPlaylist(
                listOf(
                    MediaItemData.Builder("v").setDurationUs(60_000_000L)
                        .setTracks(Tracks(listOf(Tracks.Group(group, false, IntArray(1) { C.FORMAT_HANDLED }, booleanArrayOf(true)))))
                        .build(),
                ),
            )
            .setPlaybackState(Player.STATE_READY)
            .build()

        override fun handleSetTrackSelectionParameters(parameters: TrackSelectionParameters): ListenableFuture<*> {
            params = parameters
            return Futures.immediateVoidFuture()
        }
    }

    private fun idle() {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(25)) }
        rule.waitForIdle()
    }

    private fun leaveTouchMode(root: Any?) {
        ReflectionHelpers.callInstanceMethod<Any>(
            root, "ensureTouchMode",
            ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, false),
        )
        ReflectionHelpers.callInstanceMethod<Any>(
            root, "windowFocusChanged",
            ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, true),
        )
    }

    private fun open(trackType: Int, television: Boolean): Host {
        FormFactor.override(television)
        val controller = Robolectric.buildActivity(Host::class.java).create()
        val activity = controller.get()
        val folder = File(activity.cacheDir, "two-subtitles-test")
        OnlineSubtitles.current = OnlineSubtitles("test-key", OnlineSubtitlesStore(File(folder, "account.json")), SubtitleCache(File(folder, "cache")), "test")
        activity.setTheme(R.style.Theme_DoghiPlayer_Player)
        activity.setContentView(R.layout.activity_player)
        controller.start().resume().visible()
        if (television) leaveTouchMode(activity.window.decorView.parent)
        TrackPickerFragment.show(activity.supportFragmentManager, R.id.overlay_container, trackType)
        idle()
        if (television) {
            org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.parent?.let { leaveTouchMode(it) }
            idle()
        }
        return activity
    }

    private fun press(text: String, key: Key) {
        rule.onAllNodesWithText(text).onFirst().performKeyInput { pressKey(key) }
        idle()
    }

    private val words = TwoSubtitleWords.now
    private val find get() = words.find(OnlineSubtitles.languageName("fa"), OnlineSubtitles.languageName("de"))

    @Test
    fun `the remote changes the two languages in place and the picker stays`() {
        val activity = open(C.TRACK_TYPE_TEXT, television = true)
        rule.onNodeWithText(find).assertExists()
        rule.onNodeWithText(find).requestFocus()
        idle()
        press(find, Key.DirectionDown)
        rule.onNodeWithText(words.languages).assertIsFocused()
        press(words.languages, Key.DirectionCenter)
        assertEquals("fa" to "en", activity.twoSubtitles.languages)
        rule.onNodeWithText(words.languages).assertIsFocused()
        rule.onNodeWithText(words.find(OnlineSubtitles.languageName("fa"), OnlineSubtitles.languageName("en"))).assertExists()
        press(words.languages, Key.DirectionDown)
        press(words.every, Key.DirectionCenter)
        assertTrue(activity.twoSubtitles.everyVideo)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-xhdpi")
    fun `a tablet has the two subtitles beside its tracks`() {
        open(C.TRACK_TYPE_TEXT, television = false)
        rule.onNodeWithText(words.heading).assertExists()
        rule.onNodeWithText(find).assertExists()
    }

    @Test
    fun `the other voice is offered though the file has one sound track, and OK plays it`() {
        val activity = open(C.TRACK_TYPE_AUDIO, television = true)
        val voice = words.persianVoice + "  ·  720p"
        rule.onNodeWithText(voice).assertExists()
        rule.onNodeWithText(words.dub).assertExists()
        rule.onNodeWithText(voice).requestFocus()
        idle()
        press(voice, Key.DirectionCenter)
        assertEquals(7L, activity.chosen?.copy?.messageId)
    }
}
