package io.github.rohandroid14.gloss

import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.backup.Backup
import io.github.rohandroid14.gloss.data.backup.BackupProblem
import io.github.rohandroid14.gloss.data.backup.ImportSummary
import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.ui.settings.BackupState
import io.github.rohandroid14.gloss.ui.settings.BackupViewModel
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TIMEOUT = 30_000L

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GlossApp
    private val file = File(app.cacheDir, "backup-test.json")
    private val backup = Backup(app.database, app.words.now)

    @Before
    fun emptyLibrary() {
        app.database.clearAllTables()
        file.delete()
    }

    @After
    fun cleanUp() {
        app.database.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS fail_import")
        file.delete()
    }

    /** Everything except row numbers, which may differ between phones. */
    private suspend fun content(): Set<Pair<Word, List<Review>>> {
        val reviews = app.words.reviews.first().groupBy { it.wordId }
        return app.words.all.first()
            .map { word -> word.copy(id = 0) to reviews[word.id].orEmpty().map { it.copy(id = 0, wordId = 0) } }.toSet()
    }

    /** Real dictionary words with sources, notes, examples and reviews. */
    private suspend fun fillLibrary() {
        listOf("laconic", "halcyon", "perfidy", "ephemeral", "petrichor").forEachIndexed { i, term ->
            val match = app.dictionary.lookup(term) ?: return@forEachIndexed
            val id = app.words.add(
                NewWord(match.word, match.entries, sourceTitle = "Middlemarch, “vol. $i”", sourceType = SourceType.entries[i % 5], note = "línea 1\nline 2 😀", examples = listOf("My \"own\" sentence.")),
            )!!
            repeat(i) { app.words.recordReview(id, Rating.GOOD, ReviewKind.entries[it % 2]) }
        }
        app.words.add(NewWord("zyzzyvax", emptyList()))
        assertTrue(app.words.all.first().size >= 4)
    }

    private suspend fun BackupViewModel.settled() = withTimeout(TIMEOUT) { state.first { it !is BackupState.Working } }

    @Test
    fun exportsAndImportsThroughAFile() = runBlocking {
        fillLibrary()
        val before = content()
        val model = BackupViewModel(app)
        model.export(Uri.fromFile(file))
        assertEquals(BackupState.Done("Exported ${before.size} words."), model.settled())
        assertEquals(0, withTimeout(TIMEOUT) { model.lastExport.first { it != null } }!!.added)

        app.database.clearAllTables()
        model.open(Uri.fromFile(file))
        assertEquals(ImportSummary(before.size, 0, 0), (model.settled() as BackupState.Ready).summary)
        assertTrue("nothing is stored before the reader confirms", app.words.all.first().isEmpty())
        model.import()
        assertEquals(BackupState.Done("${before.size} words added."), model.settled())
        assertEquals(before, content())

        model.open(Uri.fromFile(file))
        assertEquals(ImportSummary(0, before.size, 0), (model.settled() as BackupState.Ready).summary)
    }

    @Test
    fun keepsWhatWasWrittenOnThisPhone() = runBlocking {
        fillLibrary()
        backup.export { file.outputStream() }
        app.database.clearAllTables()
        val entries = app.dictionary.lookup("halcyon")!!.entries
        val id = app.words.add(NewWord("Halcyon", entries, note = "Written here"))!!

        val summary = backup.import(backup.read { file.inputStream() })
        assertEquals(1, summary.alreadyHere)
        val word = app.words.observe(id).first()!!
        assertEquals("Written here", word.note)
        assertEquals("Middlemarch, “vol. 1”", word.sourceTitle)
        assertEquals(1, app.words.reviews.first().count { it.wordId == id })
    }

    @Test
    fun aFailureHalfwayChangesNothing() = runBlocking {
        fillLibrary()
        backup.export { file.outputStream() }
        app.database.clearAllTables()
        app.words.add(NewWord("only one", emptyList()))
        val before = content()
        app.database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_import BEFORE INSERT ON word WHEN (SELECT count(*) FROM word) >= 3 BEGIN SELECT RAISE(ABORT, 'full'); END",
        )
        val saved = backup.read { file.inputStream() }
        assertThrows(Exception::class.java) { runBlocking { backup.import(saved) } }
        assertEquals(before, content())
    }

    @Test
    fun refusesOtherFilesWithoutChanges() = runBlocking {
        fillLibrary()
        val before = content()
        val model = BackupViewModel(app)
        file.writeText("not a backup")
        model.open(Uri.fromFile(file))
        assertEquals(BackupState.Failed(BackupProblem.NOT_A_BACKUP), model.settled())
        model.open(Uri.fromFile(File(app.cacheDir, "missing.json")))
        assertTrue((model.settled() as BackupState.Failed).text.startsWith("The file could not be read."))
        model.export(Uri.fromFile(File("/nowhere/at/all.json")))
        assertTrue((model.settled() as BackupState.Failed).text.startsWith("The file could not be saved."))
        assertEquals(before, content())
    }

    @Test
    fun handlesALibraryOfTwoThousandWords() = runBlocking {
        val entries = app.dictionary.lookup("laconic")!!.entries
        val dao = app.database.words()
        val now = app.words.now()
        repeat(2_000) {
            val word = Word(term = "word $it", key = "word $it", entries = entries, addedAt = now - it, schedule = io.github.rohandroid14.gloss.domain.Schedule(now))
            val id = dao.insert(word)
            dao.insertReviews(List(5) { n -> Review(wordId = id, reviewedAt = now + n, rating = Rating.GOOD, kind = ReviewKind.FLASHCARD) })
        }
        val before = content()
        assertEquals(2_000, backup.export { file.outputStream() })
        app.database.clearAllTables()
        val start = System.nanoTime()
        assertEquals(ImportSummary(2_000, 0, 0), backup.import(backup.read { file.inputStream() }))
        val seconds = (System.nanoTime() - start) / 1e9
        assertEquals(before, content())
        assertTrue("import took $seconds s", seconds < 30)
    }

    @Test
    fun settingsShowBackupWidgetAndCredits() {
        ActivityScenario.launch<MainActivity>(MainActivity.intent(app, "settings")).use {
            compose.waitUntilAtLeastOneExists(hasText("There are no words to export yet."), TIMEOUT)
            compose.onNodeWithText("Export all words").assertIsNotEnabled()
            compose.onNodeWithText("Import a backup").assertExists()
            compose.onNodeWithText("CC BY-SA 4.0").performScrollTo().assertExists()
            compose.onNodeWithText("Figtree licence").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("SIL OPEN FONT LICENSE", substring = true), TIMEOUT)
            it.recreate()
            compose.waitUntilAtLeastOneExists(hasText("SIL OPEN FONT LICENSE", substring = true), TIMEOUT)
        }
    }
}
