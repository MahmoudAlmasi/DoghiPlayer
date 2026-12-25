package com.doghiplayer.ui.sponsor

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.doghiplayer.data.SettingsStore
import com.doghiplayer.data.SponsorPlace
import com.doghiplayer.data.SupportReminder
import com.doghiplayer.i18n.L
import com.doghiplayer.ui.DrainMainLooperRule
import com.doghiplayer.ui.about.SponsorTags
import com.doghiplayer.ui.about.SponsorWay
import com.doghiplayer.ui.theme.DoghiPlayerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The phone's sponsor surfaces as drawn (S3a): the quiet line of the empty Downloads page and Chats.
 * The first run's sponsor page and its three tests went with the first run's steps (2026-12-08).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class SponsorSurfacesTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val drain = DrainMainLooperRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var store: SettingsStore
    private lateinit var host: SponsorHost
    @Before
    fun setUp() {
        SupportReminder.resetSession()
        SupportReminder.asking = true
        SupportReminder.links = true
        SupportReminder.notify = true
        store = SettingsStore(SettingsStore.openDataStore(File(folder.root, "prefs/${SettingsStore.FILE_NAME}")))
        host = SponsorHost(store, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        host.way = SponsorWay.Coffee()
        host.kidsLock = false
        host.pinProfile = false
        host.gatesRead = true
    }

    @After
    fun tearDown() {
        SupportReminder.resetSession()
    }

    @Test
    fun theQuietLineIsLetInAndOpensTheSheet() {
        runBlocking {
            store.noteSupportFirstSeen(System.currentTimeMillis() - 10L * 24 * 60 * 60 * 1000)
        }
        rule.setContent {
            DoghiPlayerTheme {
                CompositionLocalProvider(LocalSponsor provides host) { SponsorQuietRow() }
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(L.supportPlaceEmpty, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(SponsorPlace.Empty in host.cards)
        rule.onNodeWithTag(SponsorTags.CARD).performClick()
        rule.waitUntil(5_000) { host.ask?.place == SponsorPlace.Empty }
        assertTrue(host.ask?.asking == true)
    }
}
