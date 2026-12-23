package io.github.rohandroid14.gloss

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.dictionary.DictionaryUnavailableException
import io.github.rohandroid14.gloss.data.dictionary.OfflineDictionary
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Always uses the sample dictionary, also when the app contains the full one. */
fun sampleDictionary(directory: File, open: () -> InputStream = ::openSample): OfflineDictionary =
    OfflineDictionary(InstrumentationRegistry.getInstrumentation().targetContext, directory, open)

fun openSample(): InputStream = InstrumentationRegistry.getInstrumentation().context.assets.open("dictionary.db")

@RunWith(AndroidJUnit4::class)
class OfflineDictionaryTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "test-dictionary").apply { deleteRecursively() }
    private val dictionary = sampleDictionary(directory)

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    private suspend fun search(text: String) = dictionary.search(text).map { it.word }

    private suspend fun closest(text: String) = dictionary.closest(text).firstOrNull()?.word

    @Test
    fun searchPutsTheExactWordFirst() = runTest {
        assertEquals("conic", search("Conic").first())
        assertEquals(setOf("laconic", "laconism"), search("lacon").toSet())
        assertEquals("run", search("ran").first())
        assertEquals("run", search("run").first())
        assertTrue(search("zzzz").isEmpty())
        assertTrue(search(" ").isEmpty())
    }

    @Test
    fun lookupReadsEveryField() = runTest {
        val entry = dictionary.lookup("Laconic")!!.entries.first()
        assertEquals("adjective", entry.partOfSpeech)
        assertTrue(entry.ipa.first().startsWith("/"))
        assertTrue(entry.etymology.isNotEmpty() && "Etymology tree" !in entry.etymology)
        assertTrue(entry.senses.first().gloss.isNotEmpty() && entry.senses.any { it.examples.isNotEmpty() })
        assertNull(dictionary.lookup("lacon"))
        assertNull(dictionary.lookup(""))
    }

    @Test
    fun formsAndSpellingsLeadToTheHeadword() = runTest {
        val expected = mapOf(
            "ran" to "run",
            "perfidies" to "perfidy",
            "obfuscated" to "obfuscate",
            "kicked the bucket" to "kick the bucket",
            "hot dogs" to "hot dog",
            "deja vu" to "déjà vu",
            "ad-hoc" to "ad hoc",
            "well being" to "well-being",
            "left" to "left",
        )
        assertEquals(expected, expected.mapValues { dictionary.lookup(it.key)?.word })
    }

    @Test
    fun regionalSpellingsKeepTheReadersSpelling() = runTest {
        val colour = dictionary.lookup("colour")!!
        assertEquals("colour", colour.word)
        assertEquals(dictionary.lookup("color")!!.entries, colour.entries)
        assertEquals("colour", dictionary.lookup("colours")!!.word)
    }

    @Test
    fun closestForgivesSpellingAndMishearing() = runTest {
        val expected = mapOf(
            "lakonic" to "laconic",
            "petricore" to "petrichor",
            "petra core" to "petrichor",
            "sussurus" to "susurrus",
            "saunder" to "sonder",
            "lime rinse" to "limerence",
            "obfusticate" to "obfuscate",
            "laconic" to "laconic",
        )
        assertEquals(expected, expected.mapValues { closest(it.key) })
        assertNull(closest("?"))
    }

    @Test
    fun randomGivesOrdinaryWordsOfTheKind() = runTest {
        val verbs = dictionary.random("verb", 3, setOf("run"))
        assertEquals(3, verbs.map { it.word }.distinct().size)
        assertTrue(verbs.all { it.entries.first().partOfSpeech == "verb" && it.entries.first().senses.isNotEmpty() })

        val nouns = dictionary.random("noun", 100, setOf("garden")).map { it.word }
        assertTrue("garden" !in nouns && "bastard" !in nouns && "kitchen" in nouns)
        assertEquals("topped up with nouns", 3, dictionary.random("proverb", 3, emptySet()).size)
    }

    @Test
    fun tellsTheDateOfItsSource() = runTest {
        assertTrue(dictionary.sourceDate()!!.matches(Regex("\\d{4}-\\d\\d-\\d\\d")))
    }

    @Test
    fun reportsAFailedCopyAndRecovers() {
        var broken = true
        val dictionary = sampleDictionary(directory) { if (broken) throw IOException("gone") else openSample() }
        assertThrows(DictionaryUnavailableException::class.java) { runTest { dictionary.lookup("laconic") } }
        broken = false
        runTest { assertEquals("laconic", dictionary.lookup("laconic")!!.word) }
    }

    @Test
    fun replacesADamagedCopy() = runTest {
        dictionary.prepare()
        val copy = directory.listFiles()!!.single()
        // Everything after the header, so that SQLite opens the file and then finds it broken.
        RandomAccessFile(copy, "rw").use { file ->
            file.seek(100)
            file.write(ByteArray((file.length() - 100).toInt()) { 0x5a })
        }
        assertEquals("laconic", sampleDictionary(directory).lookup("laconic")!!.word)
    }

    /** The tables are fine here, but the text in them cannot be unpacked. */
    @Test
    fun damagedEntriesAreReplaced() = runTest {
        dictionary.prepare()
        val copy = directory.listFiles()!!.single()
        SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE entry SET data = zeroblob(length(data))")
        }
        assertEquals("laconic", sampleDictionary(directory).lookup("laconic")!!.word)
    }

    /** The app's own dictionary may be the full one, and must be readable by this version of the app. */
    @Test
    fun theDictionaryInTheAppWorks() = runTest {
        val app = context.applicationContext as GlossApp
        assertEquals("laconic", app.dictionary.lookup("laconic")!!.word)
        assertEquals("petrichor", app.dictionary.closest("petricore").first().word)
        assertNotEquals(null, app.dictionary.sourceDate())
        val file = File(context.noBackupFilesDir, "dictionary").listFiles()!!.single { it.name.endsWith(".db") }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("PRAGMA quick_check", null).use {
                it.moveToFirst()
                assertEquals("ok", it.getString(0))
            }
        }
    }
}
