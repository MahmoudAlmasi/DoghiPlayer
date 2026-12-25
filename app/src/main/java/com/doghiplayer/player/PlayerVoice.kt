package com.doghiplayer.player

import android.content.ActivityNotFoundException
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import com.doghiplayer.data.DeviceQuirks
import com.doghiplayer.data.VoiceRoute
import com.doghiplayer.platform.JobFailures
import com.doghiplayer.ui.components.heardIn
import com.doghiplayer.ui.components.speechIntent
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The player's microphone. The video waits while the device's speech service listens, since the film
 * would be heard with the viewer, and goes on once what was said is done.
 */
class PlayerVoice(
    private val activity: FragmentActivity,
    private val player: () -> Player?,
    private val say: (String) -> Unit,
    /** Does a command (null: none was understood) and answers whether the video goes on as it was. */
    private val act: (VoiceCommand?, List<String>) -> Boolean,
) {
    private var wasPlaying = false

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        answered(heardIn(result.resultCode, result.data))
    }

    fun listen() {
        val words = VoiceWords.now
        val intent = speechIntent(words.playerPrompt, VoiceWords.LANGUAGE)
        val installed = intent.resolveActivity(activity.packageManager) != null
        if (DeviceQuirks.remote(activity).voiceRoute(installed) != VoiceRoute.Recognizer) return say(words.missing)
        wasPlaying = player()?.playWhenReady == true
        player()?.pause()
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            say(words.missing)
            goOn()
        } catch (_: SecurityException) {
            say(words.missing)
            goOn()
        }
    }

    private fun answered(heard: List<String>?) {
        activity.lifecycleScope.launch {
            try {
                // On a stick short of memory the player is let go while the service is in front, and built again now.
                withTimeoutOrNull(BACK_MS) { while (player() == null) delay(LOOK_MS) } ?: return@launch
                if (heard == null || act(heard.firstNotNullOfOrNull(VoiceCommands::parse), heard)) goOn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                JobFailures.handle("player voice", e)
            }
        }
    }

    private fun goOn() {
        if (wasPlaying) player()?.play()
        wasPlaying = false
    }

    private companion object {
        const val BACK_MS = 15_000L
        const val LOOK_MS = 100L
    }
}
