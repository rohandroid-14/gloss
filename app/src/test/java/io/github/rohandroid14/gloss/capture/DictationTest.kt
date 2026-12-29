package io.github.rohandroid14.gloss.capture

import io.github.rohandroid14.gloss.speech.Dictation
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.SpeechInput
import io.github.rohandroid14.gloss.speech.SpeechProblem
import io.github.rohandroid14.gloss.ui.add.AddTarget
import io.github.rohandroid14.gloss.ui.edit.FormField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationTest {
    private class RecordingSpeech : SpeechInput {
        val listeners = mutableListOf<(Hearing) -> Unit>()
        var lastSlowly = false
        var finishCalls = 0
        var cancelCalls = 0
        var releaseCalls = 0

        val current: (Hearing) -> Unit get() = listeners.last()

        override fun listen(slowly: Boolean, onChange: (Hearing) -> Unit) {
            lastSlowly = slowly
            listeners += onChange
            onChange(Hearing.Starting)
        }

        override fun finish() {
            finishCalls++
        }

        override fun cancel() {
            cancelCalls++
        }

        override fun release() {
            releaseCalls++
        }

        fun say(text: String) = current(Hearing.Heard(listOf(text)))
        fun fail(problem: SpeechProblem) = current(Hearing.Failed(problem))
    }

    private fun continuousDictation(speech: RecordingSpeech, onHeard: (AddTarget, List<String>) -> Unit) =
        Dictation<AddTarget>(
            input = speech,
            isSlow = { it == AddTarget.Spelling || it is AddTarget.Form },
            isContinuous = { it is AddTarget.Form },
            onHeard = onHeard,
        )

    @Test
    fun continuousModeAppendsMultipleChunksAndStaysListeningUntilFinish() {
        val speech = RecordingSpeech()
        val chunks = mutableListOf<String>()
        val target = AddTarget.Form(FormField.Note)
        val dictation = continuousDictation(speech) { _, alts -> chunks += alts.first() }

        dictation.listen(target)
        assertTrue(speech.lastSlowly)
        assertEquals(Hearing.Starting, dictation.state.value.hearing)

        speech.current(Hearing.Listening(level = 0.4f))
        speech.say("first clause")
        assertEquals(listOf("first clause"), chunks)
        assertEquals(2, speech.listeners.size)
        // Silent restart suppresses Starting so the UI stays on Listening without flickering.
        assertEquals(target, dictation.state.value.target)
        assertEquals(Hearing.Listening(), dictation.state.value.hearing)

        speech.say("second clause")
        assertEquals(listOf("first clause", "second clause"), chunks)
        assertEquals(3, speech.listeners.size)
        assertEquals(Hearing.Listening(), dictation.state.value.hearing)

        dictation.finish()
        assertEquals(1, speech.finishCalls)
        speech.say("final clause")

        assertEquals(listOf("first clause", "second clause", "final clause"), chunks)
        assertEquals(3, speech.listeners.size)
        assertNull(dictation.state.value.target)
        assertEquals(Hearing.Off, dictation.state.value.hearing)
    }

    @Test
    fun continuousModeSurvivesIdlePausesUpToMaxThenEndsCleanly() {
        val speech = RecordingSpeech()
        val chunks = mutableListOf<String>()
        val target = AddTarget.Form(FormField.Note)
        val dictation = continuousDictation(speech) { _, alts -> chunks += alts.first() }

        dictation.listen(target)
        speech.say("thought one")
        assertEquals(2, speech.listeners.size)

        repeat(Dictation.MAX_IDLE_ROUNDS) { round ->
            val problem = if (round % 2 == 0) SpeechProblem.NO_SPEECH else SpeechProblem.NO_MATCH
            speech.fail(problem)
            assertEquals(target, dictation.state.value.target)
            assertEquals(Hearing.Listening(), dictation.state.value.hearing)
            assertEquals(3 + round, speech.listeners.size)
        }

        // Next idle failure after MAX_IDLE_ROUNDS finishes quietly because text was already spoken.
        val before = speech.listeners.size
        speech.fail(SpeechProblem.NO_SPEECH)
        assertEquals(before, speech.listeners.size)
        assertNull(dictation.state.value.target)
        assertEquals(Hearing.Off, dictation.state.value.hearing)
    }

    @Test
    fun continuousModeSurfacesNoSpeechAfterIdleLimitWhenNothingWasSpoken() {
        val speech = RecordingSpeech()
        val target = AddTarget.Form(FormField.Note)
        val dictation = continuousDictation(speech) { _, _ -> }

        dictation.listen(target)
        repeat(Dictation.MAX_IDLE_ROUNDS) {
            speech.fail(SpeechProblem.NO_SPEECH)
            assertEquals(Hearing.Listening(), dictation.state.value.hearing)
        }

        speech.fail(SpeechProblem.NO_SPEECH)
        assertEquals(target, dictation.state.value.target)
        assertEquals(Hearing.Failed(SpeechProblem.NO_SPEECH), dictation.state.value.hearing)
    }

    @Test
    fun continuousModeResetsIdleCountAfterSpokenChunk() {
        val speech = RecordingSpeech()
        val target = AddTarget.Form(FormField.Note)
        val dictation = continuousDictation(speech) { _, _ -> }

        dictation.listen(target)
        repeat(Dictation.MAX_IDLE_ROUNDS) { speech.fail(SpeechProblem.NO_SPEECH) }
        speech.say("still thinking")
        repeat(Dictation.MAX_IDLE_ROUNDS) {
            speech.fail(SpeechProblem.NO_MATCH)
            assertEquals(Hearing.Listening(), dictation.state.value.hearing)
        }

        speech.fail(SpeechProblem.NO_SPEECH)
        assertEquals(Hearing.Off, dictation.state.value.hearing)
    }

    @Test
    fun continuousModeEndsQuietlyAfterFinishWhenTextWasSpoken() {
        val speech = RecordingSpeech()
        val target = AddTarget.Form(FormField.Note)
        val dictation = continuousDictation(speech) { _, _ -> }

        dictation.listen(target)
        speech.say("already captured")
        dictation.finish()
        speech.fail(SpeechProblem.NO_SPEECH)

        assertNull(dictation.state.value.target)
        assertEquals(Hearing.Off, dictation.state.value.hearing)

        // Even a non-idle error on finish stays quiet when speech was already captured.
        dictation.listen(target)
        speech.say("captured again")
        dictation.finish()
        speech.fail(SpeechProblem.NETWORK)

        assertNull(dictation.state.value.target)
        assertEquals(Hearing.Off, dictation.state.value.hearing)
    }

    @Test
    fun continuousModeSurfacesRealErrorsImmediatelyWithoutRetrying() {
        for (problem in listOf(SpeechProblem.NETWORK, SpeechProblem.NO_PERMISSION)) {
            val speech = RecordingSpeech()
            val target = AddTarget.Form(FormField.Note)
            val dictation = continuousDictation(speech) { _, _ -> }

            dictation.listen(target)
            speech.fail(problem)

            assertEquals(1, speech.listeners.size)
            assertEquals(target, dictation.state.value.target)
            assertEquals(Hearing.Failed(problem), dictation.state.value.hearing)
        }
    }

    @Test
    fun nonContinuousModeStopsAfterFirstHeardAndDoesNotRetryNoSpeech() {
        val speech = RecordingSpeech()
        val heard = mutableListOf<String>()
        val dictation = continuousDictation(speech) { _, alts -> heard += alts.first() }

        dictation.listen(AddTarget.Word)
        assertFalse(speech.lastSlowly)
        speech.say("laconic")

        assertEquals(listOf("laconic"), heard)
        assertEquals(1, speech.listeners.size)
        assertEquals(Hearing.Off, dictation.state.value.hearing)

        dictation.listen(AddTarget.Word)
        speech.fail(SpeechProblem.NO_SPEECH)
        assertEquals(2, speech.listeners.size)
        assertEquals(AddTarget.Word, dictation.state.value.target)
        assertEquals(Hearing.Failed(SpeechProblem.NO_SPEECH), dictation.state.value.hearing)
    }

    @Test
    fun cancelClearsStateAndIgnoresSubsequentCallbacks() {
        val speech = RecordingSpeech()
        val heard = mutableListOf<String>()
        val target = AddTarget.Form(FormField.Note)
        val dictation = continuousDictation(speech) { _, alts -> heard += alts.first() }

        dictation.listen(target)
        val stale = speech.current
        dictation.cancel()

        assertEquals(1, speech.cancelCalls)
        assertNull(dictation.state.value.target)
        assertEquals(Hearing.Off, dictation.state.value.hearing)

        stale(Hearing.Listening(partial = "ghost"))
        stale(Hearing.Heard(listOf("ghost")))
        stale(Hearing.Failed(SpeechProblem.NETWORK))

        assertTrue(heard.isEmpty())
        assertEquals(1, speech.listeners.size)
        assertNull(dictation.state.value.target)
        assertEquals(Hearing.Off, dictation.state.value.hearing)
    }

    @Test
    fun startingNewSessionIgnoresStaleCallbacksFromPreviousSession() {
        val speech = RecordingSpeech()
        val heard = mutableListOf<String>()
        val dictation = continuousDictation(speech) { target, alts -> heard += "$target:${alts.first()}" }

        val first = AddTarget.Form(FormField.Note)
        val second = AddTarget.Form(FormField.SourceTitle)
        dictation.listen(first)
        val firstCallback = speech.current
        dictation.listen(second)

        firstCallback(Hearing.Heard(listOf("stale")))
        assertTrue(heard.isEmpty())
        assertEquals(second, dictation.state.value.target)

        speech.say("fresh")
        assertEquals(listOf("$second:fresh"), heard)
    }
}
