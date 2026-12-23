package io.github.rohandroid14.gloss.capture

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.db.WordDao
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.DictionaryUnavailableException
import io.github.rohandroid14.gloss.data.dictionary.OnlineDictionary
import io.github.rohandroid14.gloss.data.dictionary.OnlineResult
import io.github.rohandroid14.gloss.domain.LibraryQuery
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.speech.Dictation
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.MicAnswer
import io.github.rohandroid14.gloss.speech.SpeechProblem
import io.github.rohandroid14.gloss.ui.add.AddTarget
import io.github.rohandroid14.gloss.ui.add.AddViewModel
import io.github.rohandroid14.gloss.ui.add.OnlineSearch
import io.github.rohandroid14.gloss.ui.add.help
import io.github.rohandroid14.gloss.ui.edit.EditViewModel
import io.github.rohandroid14.gloss.ui.edit.FormField
import io.github.rohandroid14.gloss.ui.edit.WordForm
import io.github.rohandroid14.gloss.ui.library.DeletedWords
import io.github.rohandroid14.gloss.ui.library.LibraryViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val dictionary = FakeDictionary(
        words = mapOf(
            "laconic" to listOf(entry("few words", "laid-back", pos = "adjective"), entry("a person", pos = "noun")),
            "laconism" to listOf(entry("brevity")),
            "sonder" to listOf(entry("others have lives")),
        ),
        close = mapOf("sondr" to listOf("sonder")),
    )
    private val dao = FakeWordDao()
    private val words = WordRepository(dao, now = { 1_000L })
    private val speech = FakeSpeech()
    private var asked = mutableListOf<String>()
    private var answer: OnlineResult = OnlineResult.Unavailable
    private val online = OnlineDictionary { asked += it; answer }

    @Before fun main() = Dispatchers.setMain(dispatcher)
    @After fun reset() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }
    private fun add(kept: SavedStateHandle = SavedStateHandle(), online: OnlineDictionary = this.online) =
        AddViewModel(dictionary, online, words, speech, kept)

    @Test
    fun speakThenSaveIsEnough() = test {
        val model = add()
        model.dictation.listen(AddTarget.Word)
        speech.say("Laconic")
        runCurrent()
        assertEquals("laconic", model.state.value.chosen?.word)
        model.save()
        runCurrent()
        assertTrue(model.state.value.saved)
        val saved = dao.stored.value.single()
        assertEquals("few words", saved.meaning)
        assertEquals(1_000L, saved.addedAt)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aWordCanBeSavedWhileThePhoneIsTooFullForTheDictionary() = test {
        var full = true
        val broken = object : Dictionary by dictionary {
            override suspend fun lookup(text: String) =
                if (full) throw DictionaryUnavailableException(true, 95_500_000, null) else dictionary.lookup(text)
        }
        val model = AddViewModel(broken, online, words, speech, SavedStateHandle())
        model.dictation.listen(AddTarget.Word)
        speech.say("Laconic")
        runCurrent()
        assertTrue(model.state.value.dictionaryProblem!!.help().contains("96 MB"))
        assertEquals("Laconic", model.state.value.chosen?.word)
        assertTrue(model.state.value.canSave)

        full = false
        model.retryDictionary()
        runCurrent()
        assertNull(model.state.value.dictionaryProblem)
        assertEquals("few words", model.state.value.chosen?.entries?.first()?.senses?.first()?.gloss)
    }

    @Test
    fun savesTheMeaningThatWasTappedAndTheForm() = test {
        val model = add()
        model.type("laconic")
        runCurrent()
        model.meaning(1, 0)
        model.form { withSource(Source("Emma", SourceType.VIDEO)).copy(note = " the uncle ").withExample().with(FormField.Example(0), "Be laconic.") }
        model.save()
        model.save()
        runCurrent()
        val saved = dao.stored.value.single()
        assertEquals("a person", saved.meaning)
        assertEquals("Emma" to SourceType.VIDEO, saved.sourceTitle to saved.sourceType)
        assertEquals("the uncle", saved.note)
        assertEquals(listOf("Be laconic."), saved.examples)
    }

    @Test
    fun choosingAnotherWordResetsTheMeaningButKeepsTheForm() = test {
        val model = add()
        model.type("laconic")
        runCurrent()
        model.meaning(0, 1)
        model.form { copy(note = "kept") }
        model.type("laconi")
        assertNull(model.state.value.chosen)
        runCurrent()
        model.choose(model.state.value.matches.last())
        runCurrent()
        with(model.state.value) {
            assertEquals("laconism", chosen?.word)
            assertEquals(0 to 0, entryIndex to senseIndex)
            assertEquals("kept", form.note)
        }
    }

    @Test
    fun unknownSpokenWordIsLookedUpOnlineWithProgress() = test {
        val reply = CompletableDeferred<OnlineResult>()
        val model = add(online = { reply.await() })
        model.dictation.listen(AddTarget.Word)
        speech.say("flibber")
        runCurrent()
        assertEquals(OnlineSearch.LOOKING, model.state.value.online)
        assertTrue("saving need not wait for the service", model.state.value.canSave)
        reply.complete(OnlineResult.Found(Match("flibber", listOf(entry("to flap")))))
        runCurrent()
        assertEquals("flibber", model.state.value.chosen?.word)
        model.save()
        runCurrent()
        assertFalse(dao.stored.value.single().definitionPending)
    }

    @Test
    fun unknownWordCanBeSavedWithoutAMeaning() = test {
        for ((result, shown) in listOf(OnlineResult.NotFound to OnlineSearch.NOT_FOUND, OnlineResult.Unavailable to OnlineSearch.UNAVAILABLE)) {
            answer = result
            val model = add()
            model.type("sondr")
            runCurrent()
            assertTrue("never asks online while typing", asked.isEmpty())
            assertEquals(listOf("sonder"), model.state.value.matches.map { it.word })
            model.lookUpOnline()
            runCurrent()
            assertEquals(shown, model.state.value.online)
            model.save()
            runCurrent()
            assertTrue(dao.stored.value.single().definitionPending)
            dao.delete(dao.stored.value.single().id)
            asked.clear()
        }
    }

    @Test
    fun aSilentServiceCountsAsUnavailable() = test {
        val model = add(online = { awaitCancellation() })
        model.type("flibber")
        runCurrent()
        model.lookUpOnline()
        advanceTimeBy(12_001)
        assertEquals(OnlineSearch.UNAVAILABLE, model.state.value.online)
        assertTrue(model.state.value.canSave)
    }

    @Test
    fun aSavedWordIsNotLookedUpOnline() = test {
        dao.insert(word("flibber"))
        val model = add()
        model.dictation.listen(AddTarget.Word)
        speech.say("flibber")
        runCurrent()
        assertEquals(1L, model.state.value.existingId)
        assertEquals(OnlineSearch.NOT_ASKED, model.state.value.online)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aFailedSaveKeepsTheDraftAndCanBeRepeated() = test {
        var full = true
        val dao = object : WordDao by dao {
            override suspend fun insert(word: Word): Long = if (full) throw SQLiteException() else this@ViewModelTest.dao.insert(word)
        }
        val model = AddViewModel(dictionary, online, WordRepository(dao) { 1_000L }, speech, SavedStateHandle())
        model.type("laconic")
        runCurrent()
        model.form { copy(note = "mine") }
        model.save()
        runCurrent()
        assertTrue(model.state.value.saveFailed)
        assertFalse(model.state.value.saved)
        full = false
        model.save()
        runCurrent()
        assertTrue(model.state.value.saved)
        assertEquals("mine", this@ViewModelTest.dao.stored.value.single().note)
    }

    @Test
    fun aMeaningChosenFromOnlineComesBackAfterTheProcessIsClosed() = test {
        answer = OnlineResult.Found(Match("flibber", listOf(entry("to flap", "to talk"))))
        val kept = SavedStateHandle()
        val first = add(kept)
        first.type("flibber")
        first.lookUpOnline()
        runCurrent()
        first.meaning(0, 1)
        val second = add(kept)
        runCurrent()
        assertEquals("flibber", second.state.value.chosen?.word)
        assertEquals(1, second.state.value.senseIndex)
    }

    @Test
    fun typingStopsAnOnlineSearch() = test {
        val reply = CompletableDeferred<OnlineResult>()
        val model = add(online = { reply.await() })
        model.type("flibber")
        runCurrent()
        model.lookUpOnline()
        runCurrent()
        model.type("laconic")
        reply.complete(OnlineResult.NotFound)
        runCurrent()
        assertEquals("laconic", model.state.value.chosen?.word)
        assertEquals(OnlineSearch.NOT_ASKED, model.state.value.online)
    }

    @Test
    fun savedWordsAreRecognisedAndLeftAlone() = test {
        dao.insert(word("laconic") { copy(note = "first") })
        val model = add()
        model.type("laconic")
        runCurrent()
        assertEquals(1L, model.state.value.existingId)
        model.save()
        runCurrent()
        assertEquals("first", dao.stored.value.single().note)
        assertFalse(model.state.value.saved)
    }

    @Test
    fun aWordAddedMeanwhileIsReportedNotDropped() = test {
        val model = add()
        model.type("laconic")
        runCurrent()
        dao.insert(word("laconic"))
        model.form { copy(note = "mine") }
        model.save()
        runCurrent()
        assertFalse(model.state.value.saved)
        assertEquals(1L, model.state.value.existingId)
        assertEquals("mine", model.state.value.form.note)
    }

    @Test
    fun spellingAndDictationGoToTheRightPlace() = test {
        val model = add()
        model.startOver(AddTarget.Spelling)
        model.dictation.listen(AddTarget.Spelling)
        assertTrue(speech.slowly)
        speech.say("ell ay see oh en eye see")
        runCurrent()
        assertEquals("laconic", model.state.value.chosen?.word)
        assertTrue(model.state.value.typing)

        model.form { copy(note = "Dorothea") }
        model.dictation.listen(AddTarget.Form(FormField.Note))
        assertFalse(speech.slowly)
        speech.say("and her uncle")
        assertEquals("Dorothea and her uncle", model.state.value.form.note)
        model.dictation.listen(AddTarget.Form(FormField.SourceTitle))
        speech.say("middlemarch")
        assertEquals("Middlemarch", model.state.value.form.sourceTitle)
        assertEquals("laconic", model.state.value.chosen?.word)
    }

    @Test
    fun aDraftComesBackAfterTheProcessIsClosed() = test {
        val kept = SavedStateHandle()
        val first = add(kept)
        first.type("laconic")
        runCurrent()
        first.meaning(1, 0)
        first.form { copy(note = "the uncle") }

        val second = add(kept)
        runCurrent()
        assertFalse("must not start listening over a draft", second.justOpened())
        with(second.state.value) {
            assertEquals("laconic", chosen?.word)
            assertEquals(1, entryIndex)
            assertEquals("the uncle", form.note)
        }
        assertTrue(add().justOpened())
    }

    @Test
    fun permissionAnswersReachTheFieldThatAsked() = test {
        val heard = mutableListOf<String>()
        val dictation = Dictation<String>(speech) { target, said -> heard += "$target: ${said.first()}" }
        dictation.awaitPermission("note")
        dictation.answer(MicAnswer.DENIED)
        assertEquals(Hearing.Failed(SpeechProblem.NO_PERMISSION), dictation.state.value.hearing)
        assertFalse(dictation.state.value.openSettings)
        dictation.awaitPermission("note")
        dictation.answer(MicAnswer.DENIED_FOR_GOOD)
        assertTrue(dictation.state.value.openSettings)
        dictation.awaitPermission("note")
        dictation.answer(MicAnswer.GRANTED)
        speech.say("hello")
        assertEquals(listOf("note: hello"), heard)
        assertEquals(Hearing.Off, dictation.state.value.hearing)
    }

    @Test
    fun editChangesOnlyWhatTheReaderChanged() = test {
        dao.insert(word("laconic") { copy(entries = listOf(entry("a", "b")), note = "old", examples = listOf("one", "two")) })
        val model = EditViewModel(1, dictionary, words, speech, SavedStateHandle())
        runCurrent()
        assertFalse(model.state.value.changed)
        model.form { copy(note = "old  ") }
        assertFalse("spaces alone are not a change", model.state.value.changed)
        model.meaning(0, 1)
        model.removeExample(0)
        assertTrue(model.state.value.changed)
        // A review recorded meanwhile must survive the edit.
        words.edit(1) { it.copy(schedule = it.schedule.copy(repetitions = 5)) }
        model.save()
        runCurrent()
        with(dao.stored.value.single()) {
            assertEquals("b", meaning)
            assertEquals(listOf("two"), examples)
            assertEquals("old", note)
            assertEquals(5, schedule.repetitions)
        }
        assertTrue(model.state.value.done)
    }

    @Test
    fun aDefinitionThatArrivesWhileEditingIsKept() = test {
        dao.insert(word("flibber") { copy(entries = emptyList(), definitionPending = true) })
        val model = EditViewModel(1, dictionary, words, speech, SavedStateHandle())
        runCurrent()
        model.form { copy(note = "typed") }
        words.edit(1) { it.copy(entries = listOf(entry("to flap")), definitionPending = false) }
        runCurrent()
        assertEquals("typed", model.state.value.form.note)
        assertEquals("to flap", model.state.value.word?.meaning)
        model.save()
        runCurrent()
        assertEquals("to flap", dao.stored.value.single().meaning)
    }

    @Test
    fun editingADeletedWordEnds() = test {
        val model = EditViewModel(9, dictionary, words, speech, SavedStateHandle())
        runCurrent()
        assertTrue(model.state.value.missing)
    }

    @Test
    fun wordFormEditsSentences() {
        val form = WordForm().withExample().withExample().with(FormField.Example(1), "b").with(FormField.Example(0), "a")
        assertEquals(listOf("a", "b"), form.examples)
        assertEquals(listOf("b"), form.withoutExample(0).examples)
        assertFalse(WordForm().withExample().hasText)
        assertEquals(form, form.withSpoken(FormField.Note, "  "))
    }

    @Test
    fun libraryCountsFiltersAndNoticesTimePassing() = test {
        var now = 100L
        dao.insert(word("halcyon", dueAt = 50))
        dao.insert(word("laconic", dueAt = 60_050))
        val model = LibraryViewModel(WordRepository(dao, now = { now }), SavedStateHandle(), background = dispatcher)
        assertNull(model.state.value)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        assertEquals(2 to 1, model.state.value!!.let { it.total to it.due })
        model.search(LibraryQuery("hal"))
        runCurrent()
        assertEquals(listOf("halcyon"), model.state.value!!.shown.map { it.term })
        assertEquals(2, model.state.value!!.total)
        now = 70_000
        advanceTimeBy(60_001)
        assertEquals(2, model.state.value!!.due)
    }

    @Test
    fun deleteCanBeUndoneOnceUntilForgotten() = test {
        dao.insert(word("halcyon") { copy(note = "summer") })
        val trash = DeletedWords(words, backgroundScope)
        trash.delete(1)
        runCurrent()
        assertTrue(dao.stored.value.isEmpty())
        trash.undo()
        trash.undo()
        runCurrent()
        assertEquals("summer", dao.stored.value.single().note)
        trash.delete(1)
        runCurrent()
        trash.forget(trash.last.value!!)
        trash.undo()
        runCurrent()
        assertTrue(dao.stored.value.isEmpty())
    }
}
