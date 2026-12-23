package io.github.rohandroid14.gloss

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.GlossDatabase
import io.github.rohandroid14.gloss.data.dictionary.OfflineDictionary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DictionaryAndLibraryTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dictionary = OfflineDictionary(context)

    @Test
    fun findsExactWordFirstThenLongerOnes() = runTest {
        assertEquals("conic", dictionary.search("Conic").first().word)
        assertEquals(setOf("laconic", "laconism"), dictionary.search("lacon").map { it.word }.toSet())
        assertTrue(dictionary.search("zzzz").isEmpty())
        assertNull(dictionary.lookup("lacon"))
        assertTrue(dictionary.lookup("laconic")!!.entries.first().etymology.isNotEmpty())
    }

    @Test
    fun savesOnceAndKeepsTheFirstNote() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, GlossDatabase::class.java).build()
        val words = WordRepository(db.words())
        val entries = dictionary.lookup("halcyon")!!.entries

        assertTrue(words.add(NewWord("halcyon", entries, note = "first")) != null)
        assertNull(words.add(NewWord("Halcyon", entries, note = "second")))

        val saved = words.all.first().single()
        assertEquals("first", saved.note)
        assertEquals(entries, saved.entries)
        db.close()
    }
}
