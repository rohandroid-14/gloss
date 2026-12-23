package io.github.rohandroid14.gloss

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.MicAccess
import io.github.rohandroid14.gloss.speech.MicAnswer
import io.github.rohandroid14.gloss.speech.SpeechInput
import io.github.rohandroid14.gloss.speech.SpeechProblem
import io.github.rohandroid14.gloss.speech.VoiceTools
import io.github.rohandroid14.gloss.ui.add.AddScreen
import io.github.rohandroid14.gloss.ui.theme.GlossTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TIMEOUT = 30_000L

/** The emulator cannot hear, so a fake recognizer and permission stand in for the phone's. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AddByVoiceTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GlossApp
    private var granted = true
    private var answer = MicAnswer.GRANTED
    private var settingsOpened = 0
    private var closed = false
    private var opened: Long? = null
    private var listener: ((Hearing) -> Unit)? = null

    private val speech = object : SpeechInput {
        override fun listen(slowly: Boolean, onChange: (Hearing) -> Unit) {
            listener = onChange
            onChange(Hearing.Listening())
        }
        override fun finish() = Unit
        override fun cancel() { listener = null }
        override fun release() = Unit
    }

    private val tools = VoiceTools(
        speech = { speech },
        mic = { onAnswer ->
            object : MicAccess {
                override val granted get() = this@AddByVoiceTest.granted
                override fun ask() = onAnswer(answer)
                override fun openSettings() { settingsOpened++ }
            }
        },
    )

    @Before
    fun emptyLibrary() = app.database.clearAllTables()

    private fun open() {
        compose.setContent { GlossTheme { AddScreen(app, { closed = true }, { opened = it }, tools = tools) } }
    }

    private fun report(hearing: Hearing) = compose.runOnIdle { checkNotNull(listener) { "Not listening" }(hearing) }

    private fun say(vararg alternatives: String) = report(Hearing.Heard(alternatives.toList()))

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), TIMEOUT)

    private fun savedWords() = runBlocking { app.words.all.first() }

    @Test
    fun speakThenSave() {
        open()
        waitFor("Say the word")
        report(Hearing.Listening("laco", 0.7f))
        waitFor("laco")
        say("laconic", "la conic")
        waitFor("Save laconic")
        compose.onNodeWithText("I heard").assertExists()
        compose.onNodeWithText("Save laconic").performClick()
        compose.waitUntil(TIMEOUT) { closed }
        assertEquals(listOf("laconic"), savedWords().map { it.term })
    }

    @Test
    fun spellAndDictateANote() {
        open()
        waitFor("Say the word")
        compose.onNodeWithText("Type or spell instead").performClick()
        waitFor("Spell it aloud")
        compose.onNodeWithText("Spell it aloud").performClick()
        waitFor("Say the letters, like L, A, C")
        say("ell ay see oh en eye see")
        waitFor("Save laconic")
        compose.onNodeWithContentDescription("Speak: note").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Finish speaking"), TIMEOUT)
        say("the uncle never says much")
        waitFor("The uncle never says much")
        compose.onNodeWithText("Save laconic").performClick()
        compose.waitUntil(TIMEOUT) { closed }
        assertEquals("The uncle never says much", savedWords().single().note)
    }

    @Test
    fun refusedMicrophoneExplainsItselfAndLeavesTyping() {
        granted = false
        answer = MicAnswer.DENIED
        open()
        waitFor("The microphone is off")
        answer = MicAnswer.DENIED_FOR_GOOD
        compose.onNodeWithText("Try again").performClick()
        waitFor("Open settings")
        compose.onNodeWithText("Open settings").performClick()
        compose.runOnIdle { assertEquals(1, settingsOpened) }
        compose.onNodeWithContentDescription("Type the word instead").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Word"), TIMEOUT)
    }

    @Test
    fun problemsOfferAnotherTry() {
        open()
        waitFor("Say the word")
        report(Hearing.Failed(SpeechProblem.NO_SPEECH))
        waitFor("I didn’t hear anything")
        compose.onNodeWithText("Try again").performClick()
        waitFor("Say the word")
        report(Hearing.Failed(SpeechProblem.NO_RECOGNIZER))
        waitFor("Voice input isn’t available")
        compose.onNodeWithText("Type the word").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Word"), TIMEOUT)
    }

    @Test
    fun savedWordOpensItsCardAndTheLastSourceIsOffered() {
        val id = runBlocking {
            val entries = app.dictionary.lookup("halcyon")!!.entries
            app.words.add(NewWord("halcyon", entries, sourceTitle = "Dracula", sourceType = SourceType.PODCAST))
        }
        open()
        waitFor("Say the word")
        say("halcyon")
        waitFor("halcyon is already in your library.")
        compose.onNodeWithText("Open halcyon").performClick()
        compose.runOnIdle { assertEquals(id, opened) }

        compose.onNodeWithContentDescription("Say the word").performClick()
        say("laconic")
        waitFor("Save laconic")
        // The suggestions sit in their own sideways row, so the page is scrolled by what is below them.
        compose.onNodeWithText("Podcast").performScrollTo()
        compose.onNodeWithText("Dracula").performClick()
        compose.onNodeWithContentDescription("Source").assertTextEquals("Dracula")
        compose.onNodeWithText("Podcast").assertIsSelected()
        compose.onNodeWithText("Save laconic").performClick()
        compose.waitUntil(TIMEOUT) { closed }
        val saved = savedWords().first { it.term == "laconic" }
        assertEquals("Dracula" to SourceType.PODCAST, saved.sourceTitle to saved.sourceType)
        assertTrue(savedWords().size == 2)
    }
}
