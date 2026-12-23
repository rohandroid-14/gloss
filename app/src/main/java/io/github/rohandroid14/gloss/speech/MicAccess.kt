package io.github.rohandroid14.gloss.speech

import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** The microphone permission, asked for on first use. */
interface MicAccess {
    val granted: Boolean

    fun ask()

    fun openSettings()
}

/** What voice input needs from the phone; tests swap both parts. */
data class VoiceTools(
    val speech: (Context) -> SpeechInput = ::deviceSpeechInput,
    val mic: @Composable (onAnswer: (MicAnswer) -> Unit) -> MicAccess = { rememberMicAccess(it) },
)

@Composable
fun rememberMicAccess(onAnswer: (MicAnswer) -> Unit): MicAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onAnswer(
            when {
                granted -> MicAnswer.GRANTED
                activity.canAskAgain() -> MicAnswer.DENIED
                else -> MicAnswer.DENIED_FOR_GOOD
            },
        )
    }
    return object : MicAccess {
        override val granted get() = context.checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED

        override fun ask() = launcher.launch(RECORD_AUDIO)

        override fun openSettings() = context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }
}

/** After a second refusal Android stops showing the question and only the settings page can change the answer. */
private fun Activity?.canAskAgain() = this?.shouldShowRequestPermissionRationale(RECORD_AUDIO) == true
