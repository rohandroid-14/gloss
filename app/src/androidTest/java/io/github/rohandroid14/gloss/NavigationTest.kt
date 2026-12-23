package io.github.rohandroid14.gloss

import android.content.Intent
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.ui.Routes
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TIMEOUT = 30_000L

/** Hasty taps, and requests from the widget, the list of recent apps and other apps. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class NavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GlossApp

    @Before
    fun emptyLibrary() = app.database.clearAllTables()

    private fun add(term: String, meaning: String) = runBlocking {
        app.words.add(NewWord(term, listOf(DictionaryEntry("noun", senses = listOf(Sense(meaning))))))!!
    }

    private fun waitFor(text: String) = try {
        compose.waitUntilAtLeastOneExists(hasText(text), TIMEOUT)
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("Waited for \"$text\" but saw ${compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().map { it.config.toString() }}", e)
    }

    private fun open(intent: Intent) = ActivityScenario.launch<MainActivity>(intent)

    @Test
    fun aDoubleTapOnBackLeavesTheLibraryInPlace() {
        val id = add("halcyon", "a calm time")
        for ((route, button) in listOf(Routes.word(id) to "Back", Routes.BROWSE to "Back", Routes.REVIEW to "Close")) {
            open(MainActivity.intent(app, route)).use {
                compose.waitUntil(TIMEOUT) { runCatching { compose.onNodeWithContentDescription(button).assertExists() }.isSuccess }
                compose.mainClock.autoAdvance = false
                compose.onNodeWithContentDescription(button).performClick()
                compose.mainClock.advanceTimeBy(60)
                compose.onNodeWithContentDescription(button).performClick()
                compose.mainClock.autoAdvance = true
                waitFor("1 word")
                compose.waitForIdle()
                compose.onNodeWithText("1 word").assertExists()
            }
        }
    }

    @Test
    fun aWordCannotBeOpenedOnceTheLibraryIsBeingLeft() {
        add("halcyon", "a calm time")
        open(MainActivity.intent(app, Routes.LIBRARY)).use {
            waitFor("halcyon")
            compose.mainClock.autoAdvance = false
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.mainClock.advanceTimeBy(60)
            compose.onNodeWithText("halcyon").performClick()
            compose.mainClock.autoAdvance = true
            waitFor("About Gloss")
            compose.waitForIdle()
            compose.onNodeWithText("Delete halcyon").assertDoesNotExist()
        }
    }

    @Test
    fun theWidgetAsksBeforeDroppingWhatIsBeingWritten() {
        val first = add("halcyon", "a calm time")
        val second = add("perfidy", "a breach of trust")
        open(MainActivity.intent(app, Routes.word(first))).use {
            waitFor("Edit")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Save changes")
            compose.onNodeWithContentDescription("Note").performScrollTo().performTextReplacement("Half a thought")
            compose.waitForIdle()
            app.startActivity(MainActivity.intent(app, Routes.word(second)))
            waitFor("Leave without saving?")
            compose.onNodeWithText("Keep editing").performClick()
            compose.waitUntilDoesNotExist(hasText("Leave without saving?"), TIMEOUT)
            compose.onNodeWithText("Half a thought").assertExists()

            app.startActivity(MainActivity.intent(app, Routes.word(second)))
            waitFor("Leave without saving?")
            compose.onNodeWithText("Discard").performClick()
            waitFor("a breach of trust")
        }
    }

    @Test
    fun theWidgetOpensAWordAtOnceWhenNothingWouldBeLost() {
        val first = add("halcyon", "a calm time")
        val second = add("perfidy", "a breach of trust")
        open(MainActivity.intent(app, Routes.word(first))).use {
            waitFor("Edit")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Save changes")
            app.startActivity(MainActivity.intent(app, Routes.word(second)))
            waitFor("a breach of trust")
        }
    }

    @Test
    fun recentAppsDoNotRepeatAnOldRequest() {
        open(MainActivity.intent(app, Routes.SETTINGS).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)).use { waitFor("0 words") }
    }

    @Test
    fun requestsForOddScreensOpenTheLibrary() {
        for (route in listOf("nonsense", "word/abc", "word/1/edit", "word/99999999999999999999", "")) {
            open(MainActivity.intent(app, route)).use { waitFor("0 words") }
        }
    }

    @Test
    fun typingGoesToTheSentenceThatWasJustAdded() {
        val id = add("halcyon", "a calm time")
        open(MainActivity.intent(app, Routes.word(id))).use {
            waitFor("Edit")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Save changes")
            compose.onNodeWithText("Add a sentence").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Sentence 1").assertIsFocused()
        }
    }
}
