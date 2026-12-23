package io.github.rohandroid14.gloss

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.GlossDatabase
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.OnlineDictionary
import io.github.rohandroid14.gloss.data.dictionary.OnlineResult
import io.github.rohandroid14.gloss.data.dictionary.PendingDefinitionsWorker
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.data.dictionary.UnknownWords
import io.github.rohandroid14.gloss.data.dictionary.fillFromDictionary
import io.github.rohandroid14.gloss.data.dictionary.fillPending
import java.io.File
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingDefinitionsTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "pending-test")
    private val offline = sampleDictionary(directory)
    private val database = Room.inMemoryDatabaseBuilder(context, GlossDatabase::class.java).build()
    private var time = 1_000L
    private val words = WordRepository(database.words()) { time }
    private val unknown = UnknownWords(context, "unknown_words_test")
    private val entries = listOf(DictionaryEntry("noun", senses = listOf(Sense("a meaning"))))

    @Before
    fun forget() = unknown.keepOnly(emptySet())

    @After
    fun cleanUp() {
        database.close()
        directory.deleteRecursively()
    }

    private suspend fun save(term: String) = words.add(NewWord(term, emptyList()))!!

    @Test
    fun fillsInWordsAndMakesThemDue() = runTest {
        save("halcyons")
        save("Glossable")
        time = 5_000
        assertTrue(fillPending(words, offline, { OnlineResult.Found(Match("glossable", entries)) }, unknown))

        val fromOffline = words.find("halcyons")!!
        assertEquals("the reader's word is kept", "halcyons", fromOffline.term)
        assertTrue(fromOffline.meaning.isNotEmpty())
        val fromOnline = words.find("glossable")!!
        assertEquals("a meaning", fromOnline.meaning)
        assertFalse(fromOnline.definitionPending)
        assertEquals(5_000, fromOnline.schedule.dueAt)
        assertTrue(fromOnline.isDue(time))
    }

    @Test
    fun aWordChangedMeanwhileIsLeftAlone() = runTest {
        val id = save("glossable")
        val own = listOf(DictionaryEntry("verb", senses = listOf(Sense("my own words"))))
        val slow = OnlineDictionary {
            words.edit(id) { it.copy(entries = own, definitionPending = false) }
            OnlineResult.Found(Match("glossable", entries))
        }
        fillPending(words, offline, slow, unknown)
        assertEquals("my own words", words.find("glossable")!!.meaning)
    }

    @Test
    fun anUnknownWordWaitsAMonth() = runTest {
        save("zzqqx")
        var asked = 0
        val online = OnlineDictionary { asked++; OnlineResult.NotFound }
        assertTrue("nothing to retry soon", fillPending(words, offline, online, unknown))
        assertTrue(fillPending(words, offline, online, unknown))
        assertEquals(1, asked)
        assertTrue(words.find("zzqqx")!!.definitionPending)

        time += 30.days.inWholeMilliseconds
        fillPending(words, offline, online, unknown)
        assertEquals(2, asked)
    }

    @Test
    fun aFailureIsRetried() = runTest {
        save("glossable")
        assertFalse(fillPending(words, offline, { OnlineResult.Unavailable }, unknown))
        assertTrue(words.find("glossable")!!.definitionPending)
        assertTrue(fillPending(words, offline, { OnlineResult.Found(Match("glossable", entries)) }, unknown))
    }

    @Test
    fun theOfflineDictionaryNeedsNoConnection() = runTest {
        save("laconic")
        save("zzqqx")
        fillFromDictionary(words, offline)
        assertFalse(words.find("laconic")!!.definitionPending)
        assertTrue(words.find("zzqqx")!!.definitionPending)
    }

    /** The real worker, with a word that needs no connection. */
    @Test
    fun theWorkerFillsTheLibrary() = runTest {
        val app = context.applicationContext as GlossApp
        app.database.clearAllTables()
        app.words.add(NewWord("laconic", emptyList()))
        val worker = TestListenableWorkerBuilder<PendingDefinitionsWorker>(app).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        assertTrue(app.words.find("laconic")!!.meaning.isNotEmpty())
        app.database.clearAllTables()
    }
}
