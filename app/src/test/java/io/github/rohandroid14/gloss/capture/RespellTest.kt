package io.github.rohandroid14.gloss.capture

import androidx.lifecycle.SavedStateHandle
import io.github.rohandroid14.gloss.data.Respelled
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.ui.edit.EditTarget
import io.github.rohandroid14.gloss.ui.edit.EditViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Correcting the spelling of a word that was saved without a meaning. */
@OptIn(ExperimentalCoroutinesApi::class)
class RespellTest {
    private val dispatcher = StandardTestDispatcher()
    private val dictionary = FakeDictionary(
        words = mapOf("laconic" to listOf(entry("few words", "laid-back")), "laconism" to listOf(entry("brevity")), "run" to listOf(entry("go fast"))),
        forms = mapOf("ran" to "run"),
        close = mapOf("lakonik" to listOf("laconic")),
    )
    private val dao = FakeWordDao(
        word("lakonick", addedAt = 5) {
            copy(entries = emptyList(), definitionPending = true, sourceTitle = "Emma", note = "the uncle", examples = listOf("mine"))
        },
        word("halcyon", addedAt = 6),
    )
    private val words = WordRepository(dao, now = { 9_000L })
    private val speech = FakeSpeech()
    private val stored get() = dao.stored.value.first { it.id == 1L }

    @Before fun main() = Dispatchers.setMain(dispatcher)
    @After fun reset() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    private fun TestScope.edit(kept: SavedStateHandle = SavedStateHandle(), dictionary: Dictionary = this@RespellTest.dictionary) =
        EditViewModel(1, dictionary, words, speech, kept).also { runCurrent() }

    /** What the background task does when it finds the old spelling. */
    private suspend fun meaningArrives() = words.edit(1) { it.copy(entries = listOf(entry("old one")), definitionPending = false) }

    @Test
    fun aKnownSpellingGetsItsMeaningAndKeepsEverythingElse() = test {
        words.recordReview(1, Rating.GOOD, ReviewKind.FLASHCARD)
        val model = edit()
        model.respell("laconic")
        runCurrent()
        model.correctedMeaning(0, 1)
        model.form { copy(note = "the other uncle") }
        model.save()
        runCurrent()
        assertTrue(model.state.value.done)
        with(stored) {
            assertEquals("laconic" to "laconic", term to key)
            assertEquals("laid-back", meaning)
            assertFalse(definitionPending)
            assertEquals(9_000L, schedule.dueAt)
            assertEquals(5L, addedAt)
            assertEquals("Emma", sourceTitle)
            assertEquals("the other uncle", note)
            assertEquals(listOf("mine"), examples)
        }
        assertEquals(1, words.reviews.first().count { it.wordId == 1L })
    }

    @Test
    fun anUnknownSpellingKeepsWaiting() = test {
        val model = edit()
        model.respell(" Lakonik ")
        runCurrent()
        assertEquals(listOf("laconic"), model.state.value.correction!!.matches.map { it.word })
        val due = stored.schedule.dueAt
        model.save()
        runCurrent()
        with(stored) {
            assertEquals("Lakonik" to "lakonik", term to key)
            assertTrue(definitionPending)
            assertEquals(due, schedule.dueAt)
        }
    }

    @Test
    fun aSpellingAlreadyInTheLibraryChangesNothing() = test {
        val before = dao.stored.value
        val model = edit()
        model.respell("Halcyon")
        runCurrent()
        assertEquals(2L, model.state.value.correction?.takenBy)
        model.save()
        runCurrent()
        assertFalse(model.state.value.done)
        assertEquals(before, dao.stored.value)
        model.respell("laconic")
        runCurrent()
        assertNull(model.state.value.correction?.takenBy)
        model.save()
        runCurrent()
        assertEquals("a refused save must not block the next one", "laconic", stored.term)
    }

    @Test
    fun aWordAddedJustBeforeSavingIsNoticed() = test {
        val model = edit()
        model.respell("laconic")
        runCurrent()
        val other = dao.insert(word("laconic"))
        model.save()
        runCurrent()
        assertEquals(other, model.state.value.correction?.takenBy)
        assertEquals("lakonick", stored.term)
    }

    @Test
    fun aMeaningThatArrivesAtTheSameMomentIsShownBeforeItIsReplaced() = test {
        meaningArrives()
        assertEquals(Respelled.MeaningArrived, words.respell(1, "laconic", emptyList()))
        assertEquals("lakonick", stored.term)
        assertEquals("old one", stored.meaning)
        assertEquals(Respelled.Saved, words.respell(1, "laconic", listOf(entry("few words")), replaceMeaning = true))
        assertEquals("few words", stored.meaning)
        assertEquals(Respelled.Missing, words.respell(99, "zebra", emptyList()))
    }

    @Test
    fun theReaderDecidesWhenAMeaningArrivesWhileCorrecting() = test {
        val keeping = edit()
        keeping.respell("laconic")
        runCurrent()
        meaningArrives()
        runCurrent()
        assertTrue("the new spelling stays on screen", keeping.state.value.respelled)
        keeping.keepSpelling()
        keeping.save()
        runCurrent()
        assertEquals("lakonick" to "old one", stored.term to stored.meaning)
    }

    @Test
    fun savingRightAfterTypingStillFindsTheMeaning() = test {
        val model = edit()
        model.respell("laconic")
        model.save()
        runCurrent()
        assertEquals("few words", stored.meaning)
    }

    @Test
    fun typingDoesNotJumpToAnotherWord() = test {
        val model = edit()
        model.respell("ran")
        runCurrent()
        assertEquals("ran", model.state.value.correction?.text)
        assertNull(model.state.value.correction?.chosen)
        model.choose(model.state.value.correction!!.matches.first())
        runCurrent()
        assertEquals("run", model.state.value.correction?.term)
    }

    @Test
    fun theSpellingCanBeSpoken() = test {
        val model = edit()
        model.dictation.listen(EditTarget.Spelling)
        assertTrue(speech.slowly)
        speech.say("L A C O N I C")
        runCurrent()
        assertEquals("laconic", model.state.value.correction?.chosen?.word)
    }

    @Test
    fun anEmptySpellingCannotBeSaved() = test {
        val model = edit()
        model.respell("  ")
        runCurrent()
        assertFalse(model.state.value.canSave)
        model.save()
        runCurrent()
        assertEquals("lakonick", stored.term)
        assertFalse(model.state.value.done)
    }

    @Test
    fun retypingTheSameSpellingIsNoChange() = test {
        val model = edit()
        model.respell("lakonick ")
        runCurrent()
        assertFalse(model.state.value.changed)
    }

    @Test
    fun aBrokenDictionaryStillLetsTheSpellingBeSaved() = test {
        val broken = object : Dictionary by dictionary {
            override suspend fun lookup(text: String): Match? = throw IOException()
        }
        val model = edit(dictionary = broken)
        model.respell("laconic")
        runCurrent()
        assertTrue(model.state.value.correction!!.unreadable)
        model.save()
        runCurrent()
        assertEquals("laconic", stored.term)
        assertTrue(stored.definitionPending)
    }

    @Test
    fun aCorrectionComesBackAfterTheProcessIsClosed() = test {
        val kept = SavedStateHandle()
        val first = edit(kept)
        first.respell("laconic")
        runCurrent()
        first.correctedMeaning(0, 1)
        val second = edit(kept)
        assertNotNull(second.state.value.correction?.chosen)
        assertEquals(1, second.state.value.correction?.meaning?.sense)
    }
}
