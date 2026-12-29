package io.github.rohandroid14.gloss.learning

import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.ui.quiz.QuizViewModel
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
class QuizViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val now = 20_000 * DAY + DAY / 2
    private lateinit var dao: InMemoryWordDao

    @Before
    fun setMain() = Dispatchers.setMain(dispatcher)

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun saved(count: Int, schedule: Schedule = Schedule(dueAt = now - DAY)): List<Word> =
        nouns.take(count).mapIndexed { i, (term, meaning) -> word(i + 1L, term, entry("noun", meaning), schedule = schedule) }

    private fun TestScope.model(words: List<Word>): QuizViewModel {
        dao = InMemoryWordDao(words)
        val stock = FakeDictionary(nouns.map { (term, meaning) -> match(term, "noun", meaning) })
        return QuizViewModel(stock, WordRepository(dao) { now }, CoroutineScope(dispatcher), Random(3), dispatcher)
            .also { advanceUntilIdle() }
    }

    private fun TestScope.answer(model: QuizViewModel, correct: Boolean) {
        val question = model.state.value.question!!
        model.answer(model.state.value.turn, if (correct) question.answer else (question.answer + 1) % question.options.size)
        advanceUntilIdle()
        assertEquals(correct, model.state.value.correct)
    }

    private fun TestScope.next(model: QuizViewModel) {
        model.next()
        advanceUntilIdle()
    }

    @Test
    fun completeQuizWithOneRepeat() = runTest(dispatcher) {
        val model = model(saved(3))
        assertEquals("1 of 3", model.state.value.progress)
        val missed = model.state.value.question!!.wordId
        answer(model, false)
        assertEquals("in 10 min", model.state.value.back)
        next(model)
        repeat(2) {
            answer(model, true)
            assertEquals("in 4 days", model.state.value.back)
            next(model)
        }
        assertEquals("Repeat 1 of 1", model.state.value.progress)
        assertEquals(missed, model.state.value.question!!.wordId)
        answer(model, true)
        assertEquals("not due again yet, so the date stays", "in 10 min", model.state.value.back)
        next(model)

        val end = model.state.value
        assertNull(end.question)
        assertEquals(2 to 3, end.right to end.total)
        assertEquals(listOf(missed), end.missed.map { it.id })
        assertEquals(listOf(Rating.AGAIN, Rating.GOOD, Rating.GOOD, Rating.GOOD), dao.reviews.value.map { it.rating })
        assertTrue(dao.reviews.value.all { it.kind == ReviewKind.QUIZ })
    }

    @Test
    fun missingTheRepeatDoesNotAskForever() = runTest(dispatcher) {
        val model = model(saved(1))
        repeat(2) {
            answer(model, false)
            next(model)
        }
        assertNull(model.state.value.question)
        assertEquals(0 to 1, model.state.value.right to model.state.value.total)
        assertEquals(1, model.state.value.missed.size)
    }

    @Test
    fun wordThatIsNotDueKeepsItsDateWhenRight() = runTest(dispatcher) {
        val schedule = Schedule(dueAt = now + 5 * DAY, intervalDays = 9, repetitions = 1, lastReviewedAt = now - 4 * DAY)
        val model = model(saved(2, schedule))
        answer(model, true)
        assertTrue(dao.words.value.all { it.schedule == schedule })
        assertEquals("in 5 days", model.state.value.back)
        next(model)
        answer(model, false)
        assertEquals(1, dao.words.value.count { it.schedule != schedule && it.schedule.lapses == 1 })
        assertEquals(2, dao.reviews.value.size)
    }

    @Test
    fun fastTapsAnswerOnce() = runTest(dispatcher) {
        val model = model(saved(2))
        val turn = model.state.value.turn
        model.next() // nothing is answered yet
        model.answer(turn, 0)
        model.answer(turn, 1)
        model.next()
        advanceUntilIdle()
        assertEquals(1, dao.reviews.value.size)
        assertEquals(0, model.state.value.chosen)
        model.next()
        model.next()
        model.answer(turn, 0)
        advanceUntilIdle()
        assertEquals(1, dao.reviews.value.size)
        assertEquals("2 of 2", model.state.value.progress)
        assertNull(model.state.value.chosen)
    }

    @Test
    fun emptyLibraryEndsAtOnce() = runTest(dispatcher) {
        val state = model(listOf(word(1, "unknownish", null))).state.value
        assertFalse(state.loading)
        assertNull(state.question)
        assertEquals(0, state.total)
    }

    @Test
    fun firstTapSelectsAndSecondTapConfirms() = runTest(dispatcher) {
        val model = model(saved(2))
        val turn = model.state.value.turn
        model.tap(turn, 0)
        advanceUntilIdle()
        assertEquals(0, model.state.value.pending)
        assertNull(model.state.value.chosen)
        assertTrue(dao.reviews.value.isEmpty())

        model.tap(turn, 0)
        advanceUntilIdle()
        assertNull(model.state.value.pending)
        assertEquals(0, model.state.value.chosen)
        assertEquals(1, dao.reviews.value.size)
    }

    @Test
    fun tappingAnotherOptionSwitchesSelectionWithoutAnswering() = runTest(dispatcher) {
        val model = model(saved(2))
        val turn = model.state.value.turn
        model.tap(turn, 0)
        model.tap(turn, 1)
        advanceUntilIdle()
        assertEquals(1, model.state.value.pending)
        assertNull(model.state.value.chosen)
        assertTrue(dao.reviews.value.isEmpty())

        model.tap(turn, 1)
        advanceUntilIdle()
        assertNull(model.state.value.pending)
        assertEquals(1, model.state.value.chosen)
        assertEquals(1, dao.reviews.value.size)
    }

    @Test
    fun tapIgnoresStaleTurnOrAlreadyAnswered() = runTest(dispatcher) {
        val model = model(saved(2))
        val turn = model.state.value.turn
        model.tap(turn - 1, 0)
        advanceUntilIdle()
        assertNull(model.state.value.pending)
        assertNull(model.state.value.chosen)
        assertTrue(dao.reviews.value.isEmpty())

        model.tap(turn, 0)
        model.tap(turn, 0)
        advanceUntilIdle()
        assertEquals(0, model.state.value.chosen)
        assertEquals(1, dao.reviews.value.size)

        model.tap(turn, 1)
        advanceUntilIdle()
        assertNull(model.state.value.pending)
        assertEquals(0, model.state.value.chosen)
        assertEquals(1, dao.reviews.value.size)
    }
}
