package io.github.rohandroid14.gloss.learning

import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.ui.flashcards.ReviewViewModel
import io.github.rohandroid14.gloss.ui.flashcards.overview
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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

private const val DAY = 86_400_000L

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var now = 20_000 * DAY + DAY / 2
    private lateinit var dao: InMemoryWordDao

    @Before
    fun setMain() = Dispatchers.setMain(dispatcher)

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun saved(count: Int): List<Word> = nouns.take(count).mapIndexed { i, (term, meaning) ->
        word(i + 1L, term, entry("noun", meaning), schedule = Schedule(dueAt = now - DAY + i))
    }

    private fun TestScope.model(words: List<Word>): ReviewViewModel {
        dao = InMemoryWordDao(words)
        return ReviewViewModel(WordRepository(dao) { now }, CoroutineScope(dispatcher)).also { advanceUntilIdle() }
    }

    private fun TestScope.rate(model: ReviewViewModel, rating: Rating) {
        model.flip()
        advanceUntilIdle()
        model.rate(model.state.value.turn, rating)
        advanceUntilIdle()
    }

    @Test
    fun reviewsOnlyDueWordsAndEnds() = runTest(dispatcher) {
        val later = word(8, "ennui", entry("noun", "Listless boredom"), schedule = Schedule(dueAt = now + 1))
        val model = model(saved(2) + later + word(9, "unknownish", null))

        assertEquals("perfidy", model.state.value.word?.term)
        assertEquals("1 of 2", model.state.value.progress)
        rate(model, Rating.GOOD)
        assertEquals("susurrus", model.state.value.word?.term)
        assertEquals("2 of 2", model.state.value.progress)
        rate(model, Rating.EASY)

        assertNull(model.state.value.word)
        assertEquals(2, model.state.value.total)
        assertTrue(model.state.value.missed.isEmpty())
        assertEquals(listOf(Rating.GOOD, Rating.EASY), dao.reviews.value.map { it.rating })
        assertTrue(dao.reviews.value.all { it.kind == ReviewKind.FLASHCARD })
        assertEquals(listOf(4, 9, 0, 0), dao.words.value.map { it.schedule.intervalDays })
    }

    @Test
    fun againCardsReturnAtTheEnd() = runTest(dispatcher) {
        val model = model(saved(2))
        rate(model, Rating.AGAIN)
        assertEquals("susurrus", model.state.value.word?.term)
        rate(model, Rating.GOOD)
        assertEquals("perfidy", model.state.value.word?.term)
        assertEquals("Repeat, 1 left", model.state.value.progress)
        rate(model, Rating.AGAIN)
        assertEquals("perfidy", model.state.value.word?.term)
        assertFalse(model.state.value.flipped)
        rate(model, Rating.GOOD)
        assertNull(model.state.value.word)
        assertEquals(listOf("perfidy"), model.state.value.missed.map { it.term })
    }

    @Test
    fun fastTapsRateOnce() = runTest(dispatcher) {
        val model = model(saved(3))
        val turn = model.state.value.turn
        model.rate(turn, Rating.GOOD) // the answer is not showing yet
        model.flip()
        model.rate(turn, Rating.EASY) // second half of a double tap on "Show meaning"
        advanceUntilIdle()
        assertTrue(dao.reviews.value.isEmpty())

        repeat(3) { model.rate(turn, Rating.GOOD) }
        runCurrent()
        model.flip() // too soon to be meant for the new card
        repeat(3) { model.rate(turn, Rating.GOOD) }
        advanceUntilIdle()
        assertEquals(1, dao.reviews.value.size)
        assertEquals("susurrus", model.state.value.word?.term)
        assertFalse(model.state.value.flipped)
    }

    @Test
    fun undoRestoresTheWordAndItsPlace() = runTest(dispatcher) {
        val words = saved(2)
        val model = model(words)
        rate(model, Rating.AGAIN)
        assertTrue(model.state.value.canUndo)
        model.undo()
        model.undo()
        advanceUntilIdle()

        assertEquals("perfidy", model.state.value.word?.term)
        assertTrue(model.state.value.flipped)
        assertFalse(model.state.value.canUndo)
        assertEquals("1 of 2", model.state.value.progress)
        assertEquals(words, dao.words.value)
        assertTrue(dao.reviews.value.isEmpty())

        model.rate(model.state.value.turn, Rating.GOOD)
        advanceUntilIdle()
        rate(model, Rating.GOOD)
        assertNull(model.state.value.word)
        model.undo() // also from the summary
        advanceUntilIdle()
        assertEquals("susurrus", model.state.value.word?.term)
        assertEquals(1, dao.reviews.value.size)
    }

    @Test
    fun undoLeavesANewerReviewAlone() = runTest(dispatcher) {
        val model = model(saved(1))
        rate(model, Rating.GOOD)
        now += 1000
        WordRepository(dao) { now }.recordReview(1, Rating.AGAIN, ReviewKind.QUIZ)
        val before = dao.words.value
        model.undo()
        advanceUntilIdle()
        assertEquals(before, dao.words.value)
        assertEquals(2, dao.reviews.value.size)
    }

    @Test
    fun deletedWordIsSkipped() = runTest(dispatcher) {
        val model = model(saved(3))
        dao.delete(2)
        rate(model, Rating.GOOD)
        assertEquals("petrichor", model.state.value.word?.term)
        assertEquals("2 of 2", model.state.value.progress)
    }

    @Test
    fun nothingDueEndsAtOnce() = runTest(dispatcher) {
        val state = model(emptyList()).state.value
        assertFalse(state.loading)
        assertNull(state.word)
        assertEquals(0, state.total)
    }

    @Test
    fun overviewCountsAndSaysWhatIsNext() {
        val pending = word(9, "unknownish", null)
        val future = saved(1).single().copy(schedule = Schedule(dueAt = now + DAY / 2))
        assertEquals(0, overview(emptyList(), now, ZoneOffset.UTC).words)
        assertEquals(0, overview(listOf(pending), now, ZoneOffset.UTC).ready)
        overview(listOf(pending, future), now, ZoneOffset.UTC).let {
            assertEquals(listOf(2, 0, 1), listOf(it.words, it.due, it.pending))
            assertEquals("tomorrow", it.nextReview)
        }
        assertEquals(3, overview(saved(3), now, ZoneOffset.UTC).due)
    }
}
