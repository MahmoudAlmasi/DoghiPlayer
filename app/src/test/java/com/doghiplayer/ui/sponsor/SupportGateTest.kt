package com.doghiplayer.ui.sponsor

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.doghiplayer.BuildConfig
import com.doghiplayer.data.SupportReminder
import com.doghiplayer.i18n.Translator
import com.doghiplayer.ui.about.SponsorWays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The one build flag (`-PdoghiSupport=on|off`, [BuildConfig.SUPPORT_ENABLED]) and what hangs on it:
 * App turns the three sponsor gates on or off with it, and the Google Play build (`-PdoghiPlay=true`,
 * where it is off by default and `on` fails the build) has no support surface and no billing.
 * Run it both ways: the plain run (flag on), `-PdoghiSupport=off`, and `-PdoghiPlay=true`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupportGateTest {

    @Test
    fun theThreeGatesFollowTheFlag() {
        val on = BuildConfig.SUPPORT_ENABLED
        assertEquals(on, SupportReminder.asking)
        assertEquals(on, SupportReminder.links)
        assertEquals(on, SupportReminder.notify)
    }

    @Test
    fun aBuildWithTheFlagOffHasNoWayToPayAndNoLinks() {
        assumeTrue(!BuildConfig.SUPPORT_ENABLED)
        val s = Translator.english()
        for (india in listOf(true, false)) assertNull(SponsorWays.of(SupportReminder.links, india, s))
        assertNull(SponsorLinks.coffee(SupportReminder.links))
        assertNull(SponsorLinks.github(SupportReminder.links))
        assertNull(SponsorLinks.upi(SupportReminder.links, 99))
        assertFalse(SupportReminder.enabled)
    }

    @Test
    fun theSupportSearchHitsFollowTheFlag() {
        val needs = com.doghiplayer.ui.settings.SettingsNeeds(vlc = false, pictureInPicture = false, logInbox = false, playNext = false, channels = false)
        val rows = com.doghiplayer.data.SettingsMap.on(com.doghiplayer.data.DeviceForm.Phone)
        for (id in listOf("support", "sponsor_reminders")) {
            val row = rows.first { it.id == id }
            assertEquals(id, BuildConfig.SUPPORT_ENABLED, needs.met(row))
        }
    }

    @Test
    fun aBuildWithTheFlagOnOffersTheWaysToPay() {
        assumeTrue(BuildConfig.SUPPORT_ENABLED)
        val s = Translator.english()
        assertTrue(SponsorWays.of(SupportReminder.links, india = true, s = s) != null)
        assertTrue(SponsorWays.of(SupportReminder.links, india = false, s = s) != null)
    }

    @Test
    fun theGooglePlayBuildHasTheFlagOffAndNoBillingPermission() {
        assumeTrue("the Google Play build only (-PdoghiPlay=true)", BuildConfig.STORE_UPDATES)
        assertFalse(BuildConfig.SUPPORT_ENABLED)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val permissions = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toList()
        assertFalse(permissions.toString(), "com.android.vending.BILLING" in permissions)
        // The reminder's two entry points are in the merged manifest but are inert with the gates off.
        assertFalse(SupportReminder.mayOpenFromIntent(asking = SupportReminder.asking, notify = SupportReminder.notify))
    }

    @Test
    fun noBuildCarriesAPlayBillingLibrary() {
        val text = File("build.gradle.kts").readText() + File("../gradle/libs.versions.toml").readText()
        for (name in listOf("billing-ktx", "play-billing", "billingclient")) assertFalse(name, text.contains(name))
    }
}
