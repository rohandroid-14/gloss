package io.github.rohandroid14.gloss.speech

import android.Manifest.permission.RECORD_AUDIO
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.edit
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private val sharedMemory = RecognizerSpeechInput.Memory()

fun deviceSpeechInput(context: Context): SpeechInput = RecognizerSpeechInput(
    AndroidRecognizers(context.applicationContext),
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    sharedMemory,
)

fun phoneLocales(): List<Locale> = LocaleList.getDefault().let { list -> List(list.size()) { list[it] } }

private class AndroidRecognizers(private val context: Context) : Recognizers {
    override val permitted get() = context.checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED
    override val onDevice get() = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    override val standard get() = SpeechRecognizer.isRecognitionAvailable(context)
    override val languages
        get() = englishVariants(phoneLocales().map { "${it.language}-${it.country}" }.filterNot { it.endsWith("-") })

    private val settings by lazy { context.getSharedPreferences("speech", Context.MODE_PRIVATE) }

    override var downloadOffered: Boolean
        get() = settings.getBoolean(OFFERED, false)
        set(value) = settings.edit { putBoolean(OFFERED, value) }

    override fun create(onDevice: Boolean): Recognizer = AndroidRecognizer(
        if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context),
    )

    private companion object {
        const val OFFERED = "download_offered"
    }
}

private class AndroidRecognizer(private val recognizer: SpeechRecognizer) : Recognizer {
    private var destroyed = false

    override fun start(language: String, slowly: Boolean, events: Recognizer.Events) {
        recognizer.setRecognitionListener(Adapter(events))
        recognizer.startListening(
            request(language).apply {
                if (slowly) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5_000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4_000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 10_000L)
                }
            },
        )
    }

    override fun stop() = recognizer.stopListening()

    override fun destroy() {
        if (destroyed) return
        destroyed = true
        recognizer.destroy()
    }

    override fun download(language: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) recognizer.triggerModelDownload(request(language))
    }

    private fun request(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .apply {
            // Offensive words are words too; without this they come back as asterisks.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) putExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, false)
        }
}

private class Adapter(private val events: Recognizer.Events) : RecognitionListener {
    override fun onReadyForSpeech(params: Bundle?) = events.onReady()
    override fun onRmsChanged(rmsdB: Float) = events.onLevel(rmsdB)
    override fun onEndOfSpeech() = events.onEndOfSpeech()
    override fun onError(error: Int) = events.onError(error)
    override fun onResults(results: Bundle?) = events.onResults(results.texts())
    override fun onPartialResults(partialResults: Bundle?) = events.onPartial(partialResults.texts().firstOrNull().orEmpty())
    override fun onBeginningOfSpeech() = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    private fun Bundle?.texts(): List<String> = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
}
