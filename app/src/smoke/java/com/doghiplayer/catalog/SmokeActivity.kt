package com.doghiplayer.catalog

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doghiplayer.announce.Announcements
import com.doghiplayer.data.AnnouncementRules
import com.doghiplayer.data.SettingsStore
import com.doghiplayer.data.Release
import com.doghiplayer.data.ReleaseAsset
import com.doghiplayer.data.UpdateState
import com.doghiplayer.data.Updates
import com.doghiplayer.data.release
import com.doghiplayer.ui.theme.DoghiPlayerTheme
import com.doghiplayer.ui.update.UpdateDialog

/**
 * The catalog as the app draws it, without the sign in an emulator cannot do: only in a build made with
 * -PdoghiSmoke=true, for scripts/doghi-smoke.sh. With the extra "update" it asks for a newer version at once
 * and opens its window. With "offer" it is offered the version in the extras instead, from the machine the
 * emulator runs on, so the whole way of an update can be walked: the window, the download, the install.
 * With "say" it is told the text in the extra as if it had just been sent; "ask" makes it wait for OK.
 */
class SmokeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = SettingsStore(applicationContext)
        intent.getStringExtra("language")?.let { kotlinx.coroutines.runBlocking { settings.setLanguage(it) } }
        intent.getStringExtra("seen")?.let { getSharedPreferences("somi_mine", MODE_PRIVATE).edit().putBoolean("seen:$it", true).commit() }
        val askUpdate = intent.getBooleanExtra("update", false)
        val offered = intent.getStringExtra("offer")?.let(::offerOf)
        if (offered != null) {
            val size = android.text.format.Formatter.formatShortFileSize(this, 38_000_000L)
            Log.i(TAG, "a size here is ${size.map { it.code.toString(16) }}, shown as ${com.doghiplayer.i18n.Translator.messages.formatter.bytes(38_000_000L).map { it.code.toString(16) }}")
            Updates.viaStore = true
            Updates.storeState(UpdateState.Available(offered))
            Updates.viaStore = false
        }
        intent.getStringExtra("say")?.let { text ->
            val message = AnnouncementRules.of(SystemClock.elapsedRealtime(), text, intent.getBooleanExtra("ask", false))
            Log.i(TAG, "said: $message, to ${Announcements.board}")
            // After the owner's page has answered: what it does not know of leaves the screen.
            if (message != null) window.decorView.postDelayed({ Announcements.board?.said(message) }, 9_000)
        }
        setContent {
            DoghiPlayerTheme {
                val state by Updates.state.collectAsStateWithLifecycle()
                var open by remember { mutableStateOf(offered != null) }
                LaunchedEffect(Unit) {
                    if (!askUpdate) return@LaunchedEffect
                    Log.i(TAG, "asked: ${Updates.check()}, ${Updates.state.value}")
                    open = Updates.state.value.release != null
                }
                Box(Modifier.fillMaxSize()) {
                    CatalogScreen(
                        settings, emptyList(), emptyList(), { _, _ -> }, {}, {}, {}, { Log.i(TAG, "said: $it") },
                        update = state.release?.version, onUpdate = { open = true },
                    )
                    if (open) UpdateDialog(onDismiss = { open = false })
                }
            }
        }
    }

    private fun offerOf(version: String): Release {
        val file = ReleaseAsset(intent.getStringExtra("url").orEmpty(), intent.getStringExtra("sha"), intent.getStringExtra("size")?.toLongOrNull() ?: 0L)
        return Release(version, Updates.RELEASES_PAGE, changes = listOf("A first change", "And a second one"), assets = mapOf("android-universal" to file))
    }

    private companion object {
        const val TAG = "doghi-smoke"
    }
}
