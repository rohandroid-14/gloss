package io.github.rohandroid14.gloss.capture

import android.speech.SpeechRecognizer as Codes
import io.github.rohandroid14.gloss.speech.Attempt
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.Recognizer
import io.github.rohandroid14.gloss.speech.RecognizerSpeechInput
import io.github.rohandroid14.gloss.speech.Recognizers
import io.github.rohandroid14.gloss.speech.SpeechProblem
import io.github.rohandroid14.gloss.speech.englishVariants
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeRecognizer(val onDevice: Boolean) : Recognizer {
    lateinit var language: String
    lateinit var events: Recognizer.Events
    var stopped = false
    var destroyed = false
    var downloads = 0

    override fun start(language: String, slowly: Boolean, events: Recognizer.Events) {
        this.language = language
        this.events = events
    }

    override fun stop() { stopped = true }
    override fun destroy() { destroyed = true }
    override fun download(language: String) { downloads++ }
}

private class FakeRecognizers(
    override val permitted: Boolean = true,
    override val onDevice: Boolean = true,
    override val standard: Boolean = true,
    private val broken: Boolean = false,
) : Recognizers {
    override val languages = listOf("en-GB", "en-IN")
    override var downloadOffered = false
    val made = mutableListOf<FakeRecognizer>()
    val last get() = made.last()
    val attempts get() = made.map { Attempt(it.onDevice, it.language) }

    override fun create(onDevice: Boolean): Recognizer {
        if (broken && onDevice) throw UnsupportedOperationException()
        return FakeRecognizer(onDevice).also { made += it }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RecognizerSpeechInputTest {
    private val scope = TestScope()
    private val memory = RecognizerSpeechInput.Memory()
    private val seen = mutableListOf<Hearing>()

    private fun listen(phone: Recognizers) = RecognizerSpeechInput(phone, scope, memory).also { it.listen { h -> seen += h } }

    @Test
    fun reportsProgressAndEveryAlternative() {
        val phone = FakeRecognizers()
        listen(phone)
        assertEquals(Hearing.Starting, seen.last())
        phone.last.events.onReady()
        assertEquals(Hearing.Listening(), seen.last())
        phone.last.events.onLevel(4f)
        assertEquals(0.5f, (seen.last() as Hearing.Listening).level, 0.01f)
        phone.last.events.onLevel(99f)
        phone.last.events.onPartial("laco")
        assertEquals(Hearing.Listening("laco", 1f), seen.last())
        phone.last.events.onResults(listOf("laconic", " ", "la conic", "laconic"))
        assertEquals(Hearing.Heard(listOf("laconic", "la conic")), seen.last())
        assertTrue(phone.last.destroyed)
    }

    @Test
    fun saysWhenPermissionOrRecognizerIsMissing() {
        listen(FakeRecognizers(permitted = false))
        assertEquals(Hearing.Failed(SpeechProblem.NO_PERMISSION), seen.last())
        listen(FakeRecognizers(onDevice = false, standard = false))
        assertEquals(Hearing.Failed(SpeechProblem.NO_RECOGNIZER), seen.last())
    }

    @Test
    fun triesOtherEnglishThenTheStandardRecognizer() {
        val phone = FakeRecognizers()
        listen(phone)
        repeat(3) { phone.last.events.onError(Codes.ERROR_LANGUAGE_UNAVAILABLE) }
        assertEquals(
            listOf(Attempt(true, "en-GB"), Attempt(true, "en-IN"), Attempt(false, "en-GB"), Attempt(false, "en-IN")),
            phone.attempts,
        )
        assertEquals("never interrupts listening", 0, phone.made.sumOf { it.downloads })
        phone.last.events.onError(Codes.ERROR_LANGUAGE_NOT_SUPPORTED)
        assertEquals(Hearing.Failed(SpeechProblem.NO_ENGLISH), seen.last())
        assertEquals(1, phone.made.sumOf { it.downloads })
        scope.advanceTimeBy(5_001)
        assertTrue(phone.made.all { it.destroyed })
    }

    @Test
    fun offersTheOnDeviceLanguageOnceWhenAnotherRecognizerWorks() {
        val phone = FakeRecognizers()
        fun hearThroughTheStandardOne() {
            memory.works = null
            listen(phone)
            while (phone.last.onDevice) phone.last.events.onError(Codes.ERROR_LANGUAGE_UNAVAILABLE)
            phone.last.events.onResults(listOf("halcyon"))
        }
        hearThroughTheStandardOne()
        assertEquals(1, phone.made.sumOf { it.downloads })
        memory.askedForDownload = false // as after a restart
        hearThroughTheStandardOne()
        assertEquals(1, phone.made.sumOf { it.downloads })
    }

    @Test
    fun releasingClosesEveryRecognizer() {
        val phone = FakeRecognizers(standard = false)
        val input = listen(phone)
        repeat(2) { phone.last.events.onError(Codes.ERROR_LANGUAGE_UNAVAILABLE) }
        scope.runCurrent()
        input.release()
        scope.runCurrent()
        assertTrue(phone.made.all { it.destroyed })
    }

    @Test
    fun remembersWhatWorked() {
        val phone = FakeRecognizers()
        val input = listen(phone)
        phone.last.events.onError(Codes.ERROR_CLIENT)
        assertEquals(Attempt(false, "en-GB"), phone.attempts.last())
        phone.last.events.onResults(listOf("halcyon"))
        input.listen { }
        assertEquals(Attempt(false, "en-GB"), phone.attempts.last())
    }

    @Test
    fun fallsBackWhenTheOnDeviceRecognizerCannotBeMade() {
        val phone = FakeRecognizers(broken = true)
        listen(phone)
        assertEquals(listOf(Attempt(false, "en-GB")), phone.attempts)
    }

    @Test
    fun doesNotRetryWhenNothingWasSaid() {
        val phone = FakeRecognizers()
        listen(phone)
        phone.last.events.onError(Codes.ERROR_SPEECH_TIMEOUT)
        assertEquals(Hearing.Failed(SpeechProblem.NO_SPEECH), seen.last())
        assertEquals(1, phone.made.size)
    }

    @Test
    fun namesTheOtherProblems() {
        val expected = mapOf(
            Codes.ERROR_NO_MATCH to SpeechProblem.NO_MATCH,
            Codes.ERROR_NETWORK to SpeechProblem.NETWORK,
            Codes.ERROR_NETWORK_TIMEOUT to SpeechProblem.NETWORK,
            Codes.ERROR_RECOGNIZER_BUSY to SpeechProblem.BUSY,
            Codes.ERROR_INSUFFICIENT_PERMISSIONS to SpeechProblem.NO_PERMISSION,
            Codes.ERROR_SERVER to SpeechProblem.OTHER,
            99 to SpeechProblem.OTHER,
        )
        expected.forEach { (code, problem) ->
            val phone = FakeRecognizers(onDevice = false)
            listen(phone)
            phone.last.events.onError(code)
            assertEquals(Hearing.Failed(problem), seen.last())
        }
    }

    @Test
    fun keepsWhatWasHeardBeforeAnError() {
        val phone = FakeRecognizers()
        listen(phone)
        phone.last.events.onPartial("perfidy")
        phone.last.events.onError(Codes.ERROR_NO_MATCH)
        assertEquals(Hearing.Heard(listOf("perfidy")), seen.last())
    }

    @Test
    fun usesThePartialTextWhenTheResultIsEmpty() {
        val phone = FakeRecognizers()
        listen(phone)
        phone.last.events.onPartial("perfidy")
        phone.last.events.onResults(emptyList())
        assertEquals(Hearing.Heard(listOf("perfidy")), seen.last())
    }

    @Test
    fun movesOnWhenARecognizerNeverAnswers() {
        val phone = FakeRecognizers()
        listen(phone)
        scope.advanceTimeBy(6_001)
        scope.runCurrent()
        assertEquals(false, phone.last.onDevice)
        scope.advanceTimeBy(6_001)
        scope.runCurrent()
        assertEquals(Hearing.Failed(SpeechProblem.OTHER), seen.last())
    }

    @Test
    fun finishingDoesNotStartAnotherRecognizer() {
        val phone = FakeRecognizers()
        val input = listen(phone)
        phone.last.events.onReady()
        input.finish()
        assertTrue(phone.last.stopped)
        phone.last.events.onError(Codes.ERROR_CLIENT)
        assertEquals(1, phone.made.size)
        assertEquals(Hearing.Failed(SpeechProblem.NO_MATCH), seen.last())
    }

    @Test
    fun ignoresARecognizerAfterCancel() {
        val phone = FakeRecognizers()
        val input = listen(phone)
        input.cancel()
        val before = seen.size
        phone.last.events.onResults(listOf("late"))
        phone.last.events.onError(Codes.ERROR_CLIENT)
        scope.advanceTimeBy(60_000)
        assertEquals(before, seen.size)
        assertTrue(phone.last.destroyed)
    }

    @Test
    fun prefersThePhonesOwnEnglish() {
        assertEquals(listOf("en-AU", "en-IN", "en-US"), englishVariants(listOf("hi-IN", "en-AU", "en-GB")))
        assertEquals(listOf("en-IN", "en-US"), englishVariants(listOf("hi-IN")))
        assertEquals(listOf("en-US", "en-IN"), englishVariants(listOf("en-US")))
    }
}
