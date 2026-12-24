package com.tmplayer.doghi

import android.os.Bundle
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
import com.tmplayer.data.SettingsStore
import com.tmplayer.data.Updates
import com.tmplayer.data.release
import com.tmplayer.ui.theme.TMPlayerTheme
import com.tmplayer.ui.update.UpdateDialog

/**
 * The catalog as the app draws it, without the sign in an emulator cannot do: only in a build made with
 * -PdoghiSmoke=true, for scripts/doghi-smoke.sh. With the extra "update" it asks for a newer version at once
 * and opens its window.
 */
class SmokeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = SettingsStore(applicationContext)
        val askUpdate = intent.getBooleanExtra("update", false)
        setContent {
            TMPlayerTheme {
                val state by Updates.state.collectAsStateWithLifecycle()
                var open by remember { mutableStateOf(false) }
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

    private companion object {
        const val TAG = "doghi-smoke"
    }
}
