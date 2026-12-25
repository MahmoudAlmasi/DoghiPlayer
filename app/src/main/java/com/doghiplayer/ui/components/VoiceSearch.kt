package com.doghiplayer.ui.components

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.doghiplayer.data.DeviceQuirks
import com.doghiplayer.data.VoiceRoute

/** What asks the device's speech service to listen: in [language] ("fa-IR"), or in the device's own. */
fun speechIntent(prompt: String, language: String? = null): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    if (language != null) {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        // Some services go by this one, and answer in the system's language without it.
        putExtra("android.speech.extra.LANGUAGE_PREFERENCE", language)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
    }
}

/** What the speech service wrote down, the likeliest first; null when nothing was said or it was closed. */
fun heardIn(resultCode: Int, data: Intent?): List<String>? {
    if (resultCode != Activity.RESULT_OK) return null
    // Another app's answer: it may hold anything.
    val said = runCatching { data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) }.getOrNull().orEmpty()
    return said.filterNotNull().filter { it.isNotBlank() }.ifEmpty { null }
}

/**
 * Dictation through whatever speech recogniser the device already has, which on this stick is the
 * mic in the remote.
 *
 * Handing the job to the system recogniser rather than driving `SpeechRecognizer` ourselves means
 * no `RECORD_AUDIO` permission: the audio is captured by the recogniser app, and DoghiPlayer only
 * ever receives the finished text.
 *
 * On Fire OS there is no recogniser an app can use (see [com.doghiplayer.data.RemoteQuirks]), so the
 * button calls [onKeyboard] instead, which opens the system keyboard: dictation lives there on a
 * Fire device. Returns null when neither route exists, so callers can leave the mic button out
 * entirely instead of offering a button that does nothing.
 */
@Composable
fun rememberVoiceSearch(
    prompt: String,
    onKeyboard: (() -> Unit)? = null,
    onResult: (String) -> Unit,
): (() -> Unit)? = rememberVoiceSearch(prompt, onKeyboard, language = null) { onResult(it.first()) }

/** The same in [language], with everything the service thinks was said, the likeliest first. */
@Composable
fun rememberVoiceSearch(
    prompt: String,
    onKeyboard: (() -> Unit)? = null,
    language: String?,
    onHeard: (List<String>) -> Unit,
): (() -> Unit)? {
    val context = LocalContext.current

    val route = remember {
        val probe = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        val installed = probe.resolveActivity(context.packageManager) != null
        DeviceQuirks.remote(context).voiceRoute(installed)
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result -> heardIn(result.resultCode, result.data)?.let(onHeard) }

    return when (route) {
        VoiceRoute.None -> null
        VoiceRoute.Keyboard -> onKeyboard
        VoiceRoute.Recognizer -> {
            {
                // A missing recogniser at this point means it was uninstalled since the probe;
                // swallowing it keeps a dead mic button from taking the whole screen down.
                val _ = runCatching { launcher.launch(speechIntent(prompt, language)) }
            }
        }
    }
}
