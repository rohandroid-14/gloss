package io.github.rohandroid14.gloss.speech

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import java.util.Locale

/** Says a word aloud with the phone's text-to-speech voice, and tells the reader when it cannot. Main thread only. */
class Speaker(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    fun speak(text: String) {
        if (context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            tell("Turn up the media volume to hear “$text”.")
        }
        val current = engine
        if (current != null && ready) {
            // The voice app can be updated or stopped while Gloss is open; then a new connection is needed.
            if (say(current, text)) return
            close()
        }
        waiting = text
        if (engine == null) connect()
    }

    fun stop() {
        waiting = null
        engine?.stop()
    }

    private fun connect() {
        var created: TextToSpeech? = null
        // Posted, because Android may answer before the constructor returns.
        created = TextToSpeech(context) { status -> main.post { onConnected(created, status) } }
        engine = created
    }

    private fun onConnected(created: TextToSpeech?, status: Int) {
        if (created == null || created !== engine) return
        val text = waiting
        waiting = null
        if (status != TextToSpeech.SUCCESS) {
            close()
            return tell("This phone has no text-to-speech voice. Install one to hear words.")
        }
        val english = voices().firstOrNull { created.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
        if (english == null) {
            close()
            return tell("The English voice isn’t installed. Add it in your phone’s text-to-speech settings.")
        }
        created.language = english
        created.setSpeechRate(0.9f)
        created.setOnUtteranceProgressListener(Progress())
        ready = true
        if (text != null && !say(created, text)) {
            close()
            tell("The voice isn’t working right now. Try again.")
        }
    }

    private fun voices(): List<Locale> =
        englishVariants(phoneLocales().map { "${it.language}-${it.country}" }).map(Locale::forLanguageTag) + Locale.ENGLISH

    private fun say(engine: TextToSpeech, text: String) =
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, text) == TextToSpeech.SUCCESS

    private fun close() {
        engine?.shutdown()
        engine = null
        ready = false
    }

    private fun tell(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    private inner class Progress : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit
        override fun onDone(utteranceId: String?) = Unit

        @Deprecated("Replaced by the version with an error code")
        override fun onError(utteranceId: String?) = Unit

        override fun onError(utteranceId: String?, errorCode: Int) {
            main.post {
                tell(
                    if (errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET) "The voice is still downloading. Try again soon."
                    else "The voice couldn’t say that. Try again.",
                )
            }
        }
    }
}
