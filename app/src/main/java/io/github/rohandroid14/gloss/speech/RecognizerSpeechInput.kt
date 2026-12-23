package io.github.rohandroid14.gloss.speech

import android.speech.SpeechRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One way to listen: a recognizer and a language, such as "en-IN". */
data class Attempt(val onDevice: Boolean, val language: String)

/** The part of Android's SpeechRecognizer this app needs, so the rules below can be tested without a microphone. */
interface Recognizer {
    interface Events {
        fun onReady()
        fun onLevel(decibels: Float)
        fun onPartial(text: String)
        fun onEndOfSpeech()
        fun onResults(alternatives: List<String>)
        fun onError(code: Int)
    }

    fun start(language: String, slowly: Boolean, events: Events)
    fun stop()
    fun destroy()

    /** Asks the phone to fetch the language for next time, where Android supports that. The phone may show a question. */
    fun download(language: String)
}

interface Recognizers {
    val permitted: Boolean
    val onDevice: Boolean
    val standard: Boolean

    /** English variants in order of preference. */
    val languages: List<String>

    /** Whether the reader was ever offered the on-device language; kept for good, so that the app never nags. */
    var downloadOffered: Boolean

    fun create(onDevice: Boolean): Recognizer
}

/** Prefers the private on-device recognizer and falls back to other variants of English, then to the phone's default one. */
class RecognizerSpeechInput(
    private val recognizers: Recognizers,
    private val scope: CoroutineScope,
    private val memory: Memory = Memory(),
) : SpeechInput {
    /** What was learned about this phone, kept while the app runs. */
    class Memory {
        var works: Attempt? = null
        var askedForDownload = false
    }

    private var session: Session? = null

    override fun listen(slowly: Boolean, onChange: (Hearing) -> Unit) {
        cancel()
        val attempts = attempts()
        when {
            !recognizers.permitted -> onChange(Hearing.Failed(SpeechProblem.NO_PERMISSION))
            attempts.isEmpty() -> onChange(Hearing.Failed(SpeechProblem.NO_RECOGNIZER))
            else -> {
                onChange(Hearing.Starting)
                Session(attempts, slowly, onChange).also { session = it }.start()
            }
        }
    }

    override fun finish() {
        session?.finish()
    }

    override fun cancel() {
        session?.close()
        session = null
    }

    override fun release() {
        cancel()
        scope.cancel()
    }

    private fun attempts(): List<Attempt> {
        val engines = listOfNotNull(true.takeIf { recognizers.onDevice }, false.takeIf { recognizers.standard })
        val all = engines.flatMap { engine -> recognizers.languages.map { Attempt(engine, it) } }
        return listOfNotNull(memory.works?.takeIf { it in all }) + all.filter { it != memory.works }
    }

    private inner class Session(
        private var attempts: List<Attempt>,
        private val slowly: Boolean,
        private val onChange: (Hearing) -> Unit,
    ) {
        private var recognizer: Recognizer? = null
        private var watchdog: Job? = null
        private var partial = ""
        private var level = 0f
        private var finishing = false

        /** A language the on-device recognizer could have after a download. */
        private var missing: String? = null

        fun start() {
            val attempt = attempts.first()
            val current = try {
                recognizers.create(attempt.onDevice)
            } catch (_: RuntimeException) {
                // Some phones claim an on-device recognizer they do not have.
                return failed(SpeechRecognizer.ERROR_CLIENT)
            }
            recognizer = current
            watch(START_TIMEOUT, SpeechRecognizer.ERROR_CLIENT)
            current.start(attempt.language, slowly, Listener(current, attempt))
        }

        fun finish() {
            finishing = true
            recognizer?.stop()
            watch(RESULT_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH)
        }

        fun close() {
            watchdog?.cancel()
            recognizer?.destroy()
            recognizer = null
        }

        private fun end(hearing: Hearing) {
            close()
            if (session === this) session = null
            onChange(hearing)
            offerDownload(hearing)
        }

        /** Waits until listening is over, because the phone shows its question on top of the app. */
        private fun offerDownload(hearing: Hearing) {
            val language = missing ?: return
            val needed = hearing == Hearing.Failed(SpeechProblem.NO_ENGLISH)
            if (memory.askedForDownload || (recognizers.downloadOffered && !needed)) return
            memory.askedForDownload = true
            recognizers.downloadOffered = true
            val onDevice = try {
                recognizers.create(onDevice = true)
            } catch (_: RuntimeException) {
                return
            }
            onDevice.download(language)
            // The request is only sent once the recognizer has connected.
            scope.launch {
                try {
                    delay(DOWNLOAD_REQUEST_TIME)
                } finally {
                    onDevice.destroy()
                }
            }
        }

        /** Some recognizers go quiet without ever reporting an error. */
        private fun watch(timeout: Long, code: Int) {
            watchdog?.cancel()
            watchdog = scope.launch {
                delay(timeout)
                failed(code)
            }
        }

        private fun failed(code: Int) {
            val attempt = attempts.first()
            val noLanguage = code in languageErrors
            if (partial.isNotEmpty() && !noLanguage) return end(Hearing.Heard(listOf(partial)))
            if (code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE && attempt.onDevice && missing == null) missing = attempt.language
            val rest = attempts.drop(1)
            val left = when {
                // Trying another recognizer now would start listening again after "Done".
                finishing -> return end(Hearing.Failed(SpeechProblem.NO_MATCH))
                noLanguage -> rest
                attempt.onDevice && code !in finalErrors -> rest.filter { !it.onDevice }
                else -> emptyList()
            }
            if (left.isEmpty()) return end(Hearing.Failed(problem(code)))
            close()
            attempts = left
            onChange(Hearing.Starting)
            start()
        }

        private inner class Listener(private val owner: Recognizer, private val attempt: Attempt) : Recognizer.Events {
            /** A recognizer that was replaced or closed may still have messages on the way. */
            private val current get() = recognizer === owner

            override fun onReady() {
                if (!current) return
                watchdog?.cancel()
                onChange(Hearing.Listening())
            }

            override fun onLevel(decibels: Float) {
                if (!current) return
                // Recognizers report roughly -2 dB for silence and 10 dB for clear speech.
                level = ((decibels + 2f) / 12f).coerceIn(0f, 1f)
                onChange(Hearing.Listening(partial, level))
            }

            override fun onPartial(text: String) {
                if (!current || text.isBlank()) return
                watchdog?.cancel()
                partial = text.trim()
                onChange(Hearing.Listening(partial, level))
            }

            override fun onEndOfSpeech() {
                if (current) watch(RESULT_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH)
            }

            override fun onResults(alternatives: List<String>) {
                if (!current) return
                val heard = alternatives.map(String::trim).filter(String::isNotEmpty).ifEmpty { listOf(partial) }
                if (heard.first().isEmpty()) return failed(SpeechRecognizer.ERROR_NO_MATCH)
                memory.works = attempt
                end(Hearing.Heard(heard.distinct()))
            }

            override fun onError(code: Int) {
                if (current) failed(code)
            }
        }
    }

    private companion object {
        const val START_TIMEOUT = 6_000L
        const val RESULT_TIMEOUT = 8_000L
        const val DOWNLOAD_REQUEST_TIME = 5_000L

        val languageErrors = setOf(
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        )

        /** Problems another recognizer would have too. */
        val finalErrors = setOf(
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_AUDIO,
        )

        fun problem(code: Int) = when (code) {
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechProblem.NO_SPEECH
            SpeechRecognizer.ERROR_NO_MATCH -> SpeechProblem.NO_MATCH
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechProblem.NO_PERMISSION
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> SpeechProblem.NO_ENGLISH
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> SpeechProblem.NETWORK
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> SpeechProblem.BUSY
            else -> SpeechProblem.OTHER
        }
    }
}

/** The phone's own English first, then Indian and American English. */
fun englishVariants(phoneLanguages: List<String>): List<String> =
    (phoneLanguages.filter { it.startsWith("en-") }.take(1) + "en-IN" + "en-US").distinct()
