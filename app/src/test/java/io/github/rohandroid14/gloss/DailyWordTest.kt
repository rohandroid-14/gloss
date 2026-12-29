package io.github.rohandroid14.gloss

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.DailyPick
import io.github.rohandroid14.gloss.domain.DailyWord
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.widget.CardLayout
import io.github.rohandroid14.gloss.widget.advanceHistory
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyWordTest {
    private val today = LocalDate.of(2026, 12, 23)

    private fun word(id: Long, memorized: Boolean = false, pending: Boolean = false) = Word(
        id, "w$id", "w$id", addedAt = id, definitionPending = pending,
        schedule = if (memorized) Schedule(0, intervalDays = 30, lastReviewedAt = 1) else Schedule(0),
    )

    private fun words(ids: LongRange) = ids.map { word(it) }

    private fun List<DailyPick>.on(day: LocalDate) = find { it.day == day }?.wordId

    /** The words shown on [days] days in a row. */
    private fun run(words: List<Word>, days: Int, start: List<DailyPick> = emptyList()): List<Long> {
        var history = start
        return (0L until days).map { day ->
            history = DailyWord.choose(history, words, today.plusDays(day))
            history.on(today.plusDays(day))!!
        }
    }

    @Test
    fun nothingToShow() {
        assertEquals(emptyList<DailyPick>(), DailyWord.choose(emptyList(), emptyList(), today))
        assertEquals(emptyList<DailyPick>(), DailyWord.choose(emptyList(), listOf(word(1, pending = true)), today))
    }

    @Test
    fun staysAllDayWhateverHappensToOtherWords() {
        val before = DailyWord.choose(emptyList(), words(1L..20), today)
        val chosen = before.on(today)!!
        assertEquals(before, DailyWord.choose(before, words(1L..500), today))
        assertEquals(before, DailyWord.choose(before, listOf(word(chosen)), today))
        assertEquals(before, DailyWord.choose(before, listOf(word(chosen, memorized = true), word(99)), today))
    }

    @Test
    fun deletedWordIsReplacedOnceAndNotByYesterdays() {
        val history = listOf(DailyPick(today.minusDays(1), 1), DailyPick(today, 2))
        val after = DailyWord.choose(history, listOf(word(1), word(3)), today)
        assertEquals(3L, after.on(today))
        assertEquals(after, DailyWord.choose(after, listOf(word(1), word(2), word(3)), today))
    }

    @Test
    fun wordThatWasDeletedFromAnEmptyLibraryLeavesNothing() {
        assertEquals(null, DailyWord.choose(listOf(DailyPick(today, 2)), emptyList(), today).on(today))
    }

    @Test
    fun showsEveryWordBeforeRepeatingOne() {
        val shown = run(words(1L..30), 90)
        assertEquals(30, shown.take(30).toSet().size)
        assertTrue(shown.zipWithNext().all { (a, b) -> a != b })
        assertNotEquals("the order looks random", shown.take(30), (1L..30).toList())
    }

    @Test
    fun twoWordsAlternateAndOneRepeats() {
        assertTrue(run(words(1L..2), 10).zipWithNext().all { (a, b) -> a != b })
        assertEquals(List(5) { 1L }, run(words(1L..1), 5))
    }

    @Test
    fun prefersWordsNotYetMemorized() {
        val library = (1L..10).map { word(it, memorized = it > 3) }
        assertTrue(run(library, 30).all { it <= 3 })
        assertTrue("memorized words fill in when nothing else is left", run(library.drop(3), 7).toSet().size == 7)
        // With a single unmemorized word, not repeating it on the next day comes first.
        val shown = run(library.drop(2), 6)
        assertTrue(shown.zipWithNext().all { (a, b) -> a != b })
        assertEquals(3, shown.count { it == 3L })
    }

    @Test
    fun neverShowsAPendingWord() {
        assertTrue(run((1L..6).map { word(it, pending = it % 2 == 0L) }, 20).all { it % 2 == 1L })
    }

    @Test
    fun goingBackADayShowsThatDaysWordAgain() {
        val library = words(1L..10)
        val first = DailyWord.choose(emptyList(), library, today)
        val next = DailyWord.choose(first, library, today.plusDays(1))
        assertEquals(next, DailyWord.choose(next, library, today)) // Travelling west across midnight.
        assertNotEquals(next.on(today), next.on(today.plusDays(1)))
    }

    @Test
    fun historyDoesNotGrowForever() {
        var history = emptyList<DailyPick>()
        repeat(1000) { history = DailyWord.choose(history, words(1L..5), today.plusDays(it.toLong())) }
        assertEquals(400, history.size)
    }

    @Test
    fun advanceHandlesEmptyPendingAndSingleWord() {
        val past = listOf(DailyPick(today.minusDays(1), 99))
        val (emptyAfter, emptyWord) = advanceHistory(past, emptyList(), today)
        assertNull(emptyWord)
        assertEquals(past, emptyAfter)

        val (pendingAfter, pendingWord) = advanceHistory(past, listOf(word(1, pending = true)), today)
        assertNull(pendingWord)
        assertEquals(past, pendingAfter)

        val only = word(7)
        val (singleAfter, singleWord) = advanceHistory(past, listOf(only, word(8, pending = true)), today)
        assertEquals(only, singleWord)
        assertEquals(7L, singleAfter.on(today))
        assertEquals(99L, singleAfter.on(today.minusDays(1)))
        val (againAfter, againWord) = advanceHistory(singleAfter, listOf(only), today)
        assertEquals(only, againWord)
        assertEquals(singleAfter, againAfter)
    }

    @Test
    fun advanceCyclesThroughAllUsableWordsAndPreservesPastDays() {
        val yesterday = today.minusDays(1)
        val library = listOf(word(1), word(2, pending = true), word(3), word(4))
        var history = listOf(DailyPick(yesterday, 4L))
        history = DailyWord.choose(history, library, today)
        val startId = history.on(today)!!
        val seen = mutableListOf(startId)

        repeat(3) {
            val (nextHistory, nextWord) = advanceHistory(history, library, today)
            history = nextHistory
            seen += nextWord!!.id
            assertEquals(4L, history.on(yesterday))
        }

        assertEquals(setOf(1L, 3L, 4L), seen.take(3).toSet())
        assertEquals("wraps back to starting word", startId, seen.last())
    }

    @Test
    fun cardLayoutKeepsTitleStrictlySmallerThanWord() {
        for ((width, height) in listOf(110 to 100, 140 to 160, 150 to 160, 250 to 110, 340 to 250, 380 to 420)) {
            for (scale in listOf(1f, 2f)) {
                val layout = CardLayout.of(DpSize(width.dp, height.dp), scale)
                assertTrue("$width x $height @ $scale", layout.titleSp < layout.wordSp - 1f)
            }
        }
        assertTrue(CardLayout.of(DpSize(150.dp, 160.dp), 1f).label)
        assertTrue(!CardLayout.of(DpSize(140.dp, 160.dp), 1f).label)
    }
}
