package io.github.rohandroid14.gloss

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.ui.Routes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TIMEOUT = 30_000L
private const val DAY = 86_400_000L

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class LearningFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as GlossApp
    private val start = System.currentTimeMillis() - 5 * DAY

    private val meanings = linkedMapOf(
        "perfidy" to "a deliberate breach of trust",
        "susurrus" to "a whispering or rustling sound",
        "petrichor" to "the scent of first rain",
        "wanderlust" to "a strong desire to travel",
    )

    @Before
    fun emptyLibrary() = app.database.clearAllTables()

    private fun save(
        term: String,
        schedule: Schedule = Schedule(dueAt = start),
        pending: Boolean = false,
        meaning: String = meanings[term].orEmpty(),
    ) = runBlocking {
        app.database.words().insert(
            Word(
                term = term,
                key = term,
                entries = if (pending) emptyList() else listOf(DictionaryEntry("noun", senses = listOf(Sense(meaning)))),
                note = if (pending) "" else "Met near the churchyard",
                sourceTitle = "Dracula",
                addedAt = start,
                definitionPending = pending,
                schedule = schedule,
            ),
        )
    }

    private fun words() = runBlocking { app.words.all.first() }.associateBy { it.term }

    private fun reviews() = runBlocking { app.words.reviews.first() }

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), TIMEOUT)

    private fun waitFor(matcher: SemanticsMatcher) = compose.waitUntilAtLeastOneExists(matcher, TIMEOUT)

    private fun open(route: String) = ActivityScenario.launch<MainActivity>(MainActivity.intent(context, route))

    /** Taps are ignored for a moment after each change, so this repeats until [result] shows. */
    private fun tapUntil(text: String, result: SemanticsMatcher) = compose.waitUntil(TIMEOUT) {
        if (!exists(result) && exists(hasText(text))) {
            compose.onNodeWithText(text).performClick()
            compose.waitForIdle()
        }
        exists(result)
    }

    private fun exists(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun completeReviewWithRepeatRotationAndUndo() {
        save("perfidy", Schedule(dueAt = start))
        save("susurrus", Schedule(dueAt = start + 1))
        open(Routes.CARDS).use { scenario ->
            waitFor("words due")
            compose.onNodeWithText("Start review").performClick()
            waitFor("1 of 2")
            compose.onNodeWithText("a deliberate breach of trust").assertDoesNotExist()

            tapUntil("Show meaning", hasText("Again"))
            waitFor("a deliberate breach of trust")
            compose.onNodeWithText("Met near the churchyard").assertExists()
            scenario.recreate()
            waitFor("a deliberate breach of trust")
            compose.onNodeWithText("10 min").assertExists()
            compose.onNodeWithText("9 days").assertExists()
            tapUntil("Again", hasText("2 of 2"))

            tapUntil("Show meaning", hasText("Again"))
            scenario.recreate()
            waitFor("2 of 2")
            tapUntil("Good", hasText("Repeat, 1 left"))
            tapUntil("Show meaning", hasText("Again"))
            tapUntil("Easy", hasText("Review done"))
            compose.onNodeWithText("You remembered 1 of 2 words the first time.").assertExists()

            assertEquals(listOf(Rating.AGAIN, Rating.GOOD, Rating.EASY), reviews().map { it.rating })
            assertEquals(4, words().getValue("susurrus").schedule.intervalDays)
            assertEquals(9, words().getValue("perfidy").schedule.intervalDays)

            compose.waitUntil(TIMEOUT) {
                compose.onNodeWithContentDescription("Undo last rating").performClick()
                compose.waitForIdle()
                exists(hasText("Hard"))
            }
            assertEquals(2, reviews().size)
            tapUntil("Hard", hasText("Review done"))
            compose.onNodeWithText("Done").performClick()
            waitFor("Nothing due")
            assertEquals(1, words().getValue("perfidy").schedule.intervalDays)
        }
    }

    @Test
    fun leavingMidwayKeepsTheRatingsGiven() {
        save("perfidy", Schedule(dueAt = start))
        save("susurrus", Schedule(dueAt = start + 1))
        open(Routes.CARDS).use {
            waitFor("Start review")
            compose.onNodeWithText("Start review").performClick()
            waitFor("1 of 2")
            tapUntil("Show meaning", hasText("Again"))
            tapUntil("Good", hasText("2 of 2"))
            compose.onNodeWithContentDescription("Close").performClick()
            waitFor("word due")
            assertEquals(1, reviews().size)
        }
    }

    @Test
    fun completeQuizWithRotationAndRepeat() {
        meanings.keys.forEach { save(it) }
        open(Routes.QUIZ).use { scenario ->
            waitFor("4 questions")
            compose.onNodeWithText("Start quiz").performClick()
            var missed: String? = null
            for (step in listOf("1 of 4", "2 of 4", "3 of 4", "4 of 4", "Repeat 1 of 1")) {
                waitFor(step)
                val (term, right) = currentQuestion()
                val pick = if (missed == null) optionsShown().first { it != right } else right
                if (missed == null) missed = term
                val answered = if (pick == right) "Correct." else "Not quite."
                tapUntil(pick, hasText(answered, substring = true))
                scenario.recreate()
                waitFor(hasText(answered, substring = true))
                compose.onNodeWithContentDescription("Right answer").assertExists()
                tapUntil("Next", hasText("Choose an answer") or hasText("Look at these again"))
            }
            waitFor("Look at these again")
            compose.onNodeWithText("3 of 4").assertExists()
            compose.onNodeWithText(missed!!).assertExists()
            assertEquals(5, reviews().size)
            assertTrue(reviews().all { it.kind == ReviewKind.QUIZ })
            assertEquals(1, words().getValue(missed).schedule.lapses)
            compose.onNodeWithText("Done").performClick()
            waitFor("Start quiz")
        }
    }

    private fun shown(text: String) = exists(hasText(text))

    /** The word being asked and the text of its right option. */
    private fun currentQuestion(): Pair<String, String> {
        val all = meanings.entries
        all.find { shown("${it.value}?") }?.let { return it.key to it.key }
        val term = all.first { shown(it.key) }
        return term.key to term.value.replaceFirstChar(Char::uppercaseChar)
    }

    private fun optionsShown() = meanings.values.map { it.replaceFirstChar(Char::uppercaseChar) }.filter(::shown)
        .ifEmpty { meanings.keys.filter(::shown) }

    @Test
    fun emptyLibraryExplainsItself() {
        open(Routes.CARDS).use {
            waitFor("No words yet")
            compose.onNodeWithText("Add a word").assertExists()
            compose.onNodeWithContentDescription("Quiz").performClick()
            waitFor(hasText("One word is enough to start.", substring = true))
        }
    }

    @Test
    fun pendingWordsAreNeverAsked() {
        save("sonderish", pending = true)
        open(Routes.CARDS).use {
            waitFor("Waiting for definitions")
            compose.onNodeWithText("Start review").assertDoesNotExist()
            compose.onNodeWithContentDescription("Quiz").performClick()
            waitFor("Waiting for definitions")
            compose.onNodeWithText("Start quiz").assertDoesNotExist()
        }
    }

    @Test
    fun oneWordLibraryCanBeReviewedAndQuizzed() {
        save("perfidy")
        open(Routes.CARDS).use {
            waitFor("word due")
            compose.onNodeWithText("Start review").performClick()
            tapUntil("Show meaning", hasText("Again"))
            tapUntil("Good", hasText("Review done"))
            compose.onNodeWithText("Done").performClick()
            waitFor("Next review in 4 days.")
            compose.onNodeWithContentDescription("Quiz").performClick()
            waitFor("1 question")
            compose.onNodeWithText("Start quiz").performClick()
            // The dictionary may have nothing to offer; both outcomes must lead back.
            waitFor(hasText("1 of 1") or hasText("Not enough words"))
            compose.onNodeWithContentDescription("Close").performClick()
            waitFor("Start quiz")
        }
    }

    @Test
    fun browsingLeavesTheScheduleAlone() {
        save("susurrus", Schedule(dueAt = start))
        save("perfidy", Schedule(dueAt = start + 40 * DAY, intervalDays = 30, repetitions = 3, lastReviewedAt = start))
        val before = words()
        open(Routes.BROWSE).use { scenario ->
            waitFor("1 of 2")
            compose.onNodeWithText("All - Shuffle").assertExists()
            compose.onNodeWithText("perfidy").performTouchInput { swipeUp() }
            waitFor("susurrus")
            compose.onNodeWithText("Show meaning").performClick()
            waitFor("a whispering or rustling sound")
            scenario.recreate()
            waitFor("a whispering or rustling sound")
            compose.onNodeWithText("Memorized").performScrollTo().performClick()
            waitFor("1 of 1")
            compose.onNodeWithText("Learning").performScrollTo().performClick()
            waitFor("No learning words")
            compose.onNodeWithText("All - Recent").performScrollTo().performClick()
            waitFor("1 of 2")
            compose.onNodeWithText("Open card").performClick()
            waitFor("Where I met it")
            assertEquals(before, words())
            assertTrue(reviews().isEmpty())
        }
    }
}
