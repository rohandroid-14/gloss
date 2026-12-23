package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.backup.BackupFile
import io.github.rohandroid14.gloss.data.backup.BackupProblem
import io.github.rohandroid14.gloss.data.backup.ImportSummary
import io.github.rohandroid14.gloss.data.backup.SavedWord
import io.github.rohandroid14.gloss.data.backup.merge
import io.github.rohandroid14.gloss.data.backup.planImport
import io.github.rohandroid14.gloss.data.backup.readBackup
import io.github.rohandroid14.gloss.data.backup.reunite
import io.github.rohandroid14.gloss.data.backup.writeBackup
import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.Schedule
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val entries = listOf(
        DictionaryEntry("adjective", listOf("/ləˈkɒnɪk/"), "From “Laconia”.", listOf(Sense("terse", listOf("rare"), listOf("a\nb \"c\""))), listOf("curt")),
        DictionaryEntry("noun", senses = listOf(Sense("one"), Sense("two"))),
    )
    private val laconic = Word(
        7, "Laconic", "laconic", entries, 1, 1, "Middlemarch", SourceType.ARTICLE, "The uncle 😀", listOf("Mine."), 1000, false,
        Schedule(9000, 4, 2.3, 2, 1, 5000),
    )
    private val review = Review(3, 7, 5000, Rating.HARD, ReviewKind.QUIZ)

    private fun bytes(vararg words: SavedWord) =
        ByteArrayOutputStream().also { writeBackup(BackupFile(exportedAt = 1, words = words.toList()), it) }.toByteArray()

    private fun read(bytes: ByteArray) = readBackup { bytes.inputStream() }

    private fun problem(text: String) = problem(text.toByteArray())

    private fun problem(bytes: ByteArray) = assertThrows(BackupProblem::class.java) { read(bytes) }.message

    @Test
    fun undoAfterAddingTheWordAgainLosesNothing() {
        val again = Word(8, "laconic", "laconic", entries, note = "New note", examples = listOf("Ours."), addedAt = 6000, schedule = Schedule(6000))
        val both = reunite(added = SavedWord(again), deleted = SavedWord(laconic, listOf(review)))
        assertEquals(8L, both.word.id)
        assertEquals("The uncle 😀\nNew note", both.word.note)
        assertEquals(listOf("Mine.", "Ours."), both.word.examples)
        assertEquals("Middlemarch", both.word.sourceTitle)
        assertEquals(laconic.schedule, both.word.schedule)
        assertEquals(1000L, both.word.addedAt)
        assertEquals(listOf(review.copy(id = 0, wordId = 8)), both.reviews)
    }

    @Test
    fun fileKeepsEverything() {
        val file = read(bytes(SavedWord(laconic, listOf(review))))
        assertEquals(SavedWord(laconic, listOf(review)), file.words.single())
        assertEquals(1, file.version)
    }

    @Test
    fun refusesFilesThatAreNotBackups() {
        for (text in listOf("", "hello", "[]", "{}", "null", "{\"version\":1,\"words\":[]}", "{\"format\":\"other\",\"version\":1}")) {
            assertEquals(text, BackupProblem.NOT_A_BACKUP, problem(text))
        }
        assertEquals(BackupProblem.NOT_A_BACKUP, problem(ByteArray(100_000) { (it * 31).toByte() }))
    }

    @Test
    fun refusesDamagedFiles() {
        val whole = bytes(SavedWord(laconic, listOf(review)))
        for (length in listOf(30, whole.size / 2, whole.size - 1)) {
            assertEquals("$length bytes", BackupProblem.DAMAGED, problem(whole.copyOf(length)))
        }
        val text = String(whole)
        assertEquals(BackupProblem.DAMAGED, problem(text + text))
        assertEquals(BackupProblem.DAMAGED, problem(text.replace("\"HARD\"", "\"BAD\"")))
        assertEquals(BackupProblem.DAMAGED, problem(text.replace("\"Laconic\"", "\" . \"")))
        assertEquals(BackupProblem.DAMAGED, problem(text.replace("\"addedAt\":1000", "\"addedAt\":\"soon\"")))
        assertEquals(BackupProblem.DAMAGED, problem(text.replace("\"intervalDays\":4", "\"intervalDays\":-4")))
    }

    @Test
    fun refusesNewerFilesEvenWhenTheirContentIsUnknown() {
        assertEquals(BackupProblem.NEWER, problem("{\"format\":\"gloss-backup\",\"version\":2,\"library\":{\"a\":[1,2]}}"))
    }

    @Test
    fun ignoresFieldsAddedLater() {
        val text = String(bytes(SavedWord(laconic))).replace("\"note\":", "\"mood\":{\"x\":1},\"note\":")
        assertEquals(laconic, read(text.toByteArray()).words.single().word)
    }

    @Test
    fun phoneTextWinsAndOnlyGapsAreFilled() {
        val here = laconic.copy(id = 2, note = "Mine", sourceTitle = "", sourceType = SourceType.BOOK, examples = emptyList(), entryIndex = 0, senseIndex = 0)
        val merged = merge(SavedWord(here), SavedWord(laconic)).word
        assertEquals(here.copy(sourceTitle = "Middlemarch", sourceType = SourceType.ARTICLE, examples = listOf("Mine.")), merged)
        val full = laconic.copy(id = 2, note = "Other", sourceTitle = "Dracula", examples = listOf("Else."))
        assertEquals(full, merge(SavedWord(full), SavedWord(laconic)).word)
    }

    @Test
    fun missingDefinitionIsFilledWithItsChosenMeaning() {
        val pending = laconic.copy(id = 2, entries = emptyList(), entryIndex = 0, senseIndex = 0, definitionPending = true)
        assertEquals("two", merge(SavedWord(pending), SavedWord(laconic)).word.meaning)
        assertEquals(false, merge(SavedWord(pending), SavedWord(laconic)).word.definitionPending)
        assertEquals(laconic.entries, merge(SavedWord(laconic), SavedWord(pending)).word.entries)
    }

    @Test
    fun latestReviewedProgressWins() {
        val older = Schedule(1, 1, lastReviewedAt = 10)
        val newer = Schedule(2, 30, lastReviewedAt = 20)
        val never = Schedule(3)
        fun merged(here: Schedule, there: Schedule) =
            merge(SavedWord(laconic.copy(schedule = here)), SavedWord(laconic.copy(schedule = there))).word.schedule
        assertEquals(newer, merged(older, newer))
        assertEquals(newer, merged(newer, older))
        assertEquals(older, merged(never, older))
        assertEquals(older, merged(older, never))
        assertEquals(never, merged(never, Schedule(99)))
        assertEquals(newer, merged(newer, newer.copy(dueAt = 77)))
    }

    @Test
    fun reviewsAreCombinedOnceAndTheFirstMeetingCounts() {
        val other = review.copy(id = 9, reviewedAt = 6000)
        val here = SavedWord(laconic.copy(id = 2, addedAt = 3000), listOf(review.copy(id = 1, wordId = 2)))
        val merged = merge(here, SavedWord(laconic, listOf(review, other)))
        assertEquals(listOf(5000L, 6000L), merged.reviews.map { it.reviewedAt })
        assertEquals(Review(0, 2, 6000, Rating.HARD, ReviewKind.QUIZ), merged.reviews.last())
        assertEquals(1000L, merged.word.addedAt)
        assertEquals(3000L, merge(here, SavedWord(laconic.copy(addedAt = 4000))).word.addedAt)
    }

    @Test
    fun planCountsAndIsStable() {
        val here = SavedWord(laconic, listOf(review))
        val newWord = SavedWord(laconic.copy(id = 7, term = "Halcyon", key = "halcyon"), listOf(review))
        val gains = SavedWord(laconic.copy(id = 8, term = "terse", key = "terse", note = ""))
        val file = BackupFile(exportedAt = 1, words = listOf(here, newWord, gains.copy(word = gains.word.copy(note = "n"))))
        val plan = planImport(listOf(here, gains), file)
        assertEquals(ImportSummary(added = 1, alreadyHere = 2, updated = 1), plan.summary)
        assertEquals(0L, plan.added.single().word.id)
        assertEquals("n", plan.updated.single().word.note)
        // Importing again changes nothing.
        assertEquals(ImportSummary(0, 3, 0), planImport(listOf(here, newWord, plan.updated.single()), file).summary)
    }

    @Test
    fun sameWordTwiceInAFileBecomesOne() {
        val twin = laconic.copy(term = "“laconic”", key = "old rule", schedule = laconic.schedule.copy(lastReviewedAt = 6000))
        val plan = planImport(emptyList(), BackupFile(exportedAt = 1, words = listOf(SavedWord(laconic, listOf(review)), SavedWord(twin, listOf(review)))))
        val only = plan.added.single()
        assertEquals("Laconic", only.word.term)
        assertEquals(6000L, only.word.schedule.lastReviewedAt)
        assertEquals(1, only.reviews.size)
        assertTrue(plan.updated.isEmpty())
    }
}
