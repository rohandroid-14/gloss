package io.github.rohandroid14.gloss

import android.view.WindowInsets
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.Respelled
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.ui.Routes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TIMEOUT = 30_000L

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class LibraryCardEditTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GlossApp

    @Before
    fun emptyLibrary() {
        app.database.clearAllTables()
        app.trash.last.value?.let(app.trash::forget)
    }

    private fun add(term: String, source: String = "", note: String = ""): Long = runBlocking {
        app.words.add(NewWord(term, app.dictionary.lookup(term)!!.entries, sourceTitle = source, note = note))!!
    }

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), TIMEOUT)

    private fun waitGone(text: String) = compose.waitUntilDoesNotExist(hasText(text), TIMEOUT)

    private fun open(route: String = Routes.LIBRARY) =
        ActivityScenario.launch<MainActivity>(MainActivity.intent(app, route))

    @Test
    fun deletedWordComesBackWithItsHistory() {
        val id = add("halcyon", note = "Childhood summers")
        add("perfidy")
        runBlocking { app.words.recordReview(id, Rating.GOOD, ReviewKind.FLASHCARD) }
        open(Routes.word(id)).use {
            waitFor("Delete halcyon")
            compose.onNodeWithText("Delete halcyon").performScrollTo().performClick()
            waitFor("Deleted halcyon")
            waitFor("1 word")
            compose.onNodeWithText("Undo").performClick()
            waitFor("2 words")
            waitGone("Deleted halcyon")
            assertEquals("Childhood summers", runBlocking { app.words.observe(id).first() }?.note)
            assertEquals(1, runBlocking { app.words.reviews.first() }.size)
        }
    }

    /** The keyboard pushes buttons up as it opens, so a tap in that moment would miss them. */
    private fun ActivityScenario<MainActivity>.waitForKeyboard() {
        compose.waitUntil(5_000) {
            var open = false
            onActivity { open = it.window.decorView.rootWindowInsets.isVisible(WindowInsets.Type.ime()) }
            open
        }
        Thread.sleep(600)
        compose.waitForIdle()
    }

    @Test
    fun editChangesMeaningAndText() {
        val id = add("laconic", "Middlemarch", "The uncle")
        open(Routes.word(id)).use { screen ->
            waitFor("Edit")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Save changes")
            compose.onNodeWithText("Laid-back; casual; not intense.").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Note").performScrollTo().performTextReplacement("The other uncle")
            screen.waitForKeyboard()
            compose.onNodeWithText("Add a sentence").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Sentence 1").performScrollTo().performTextInput("A laconic nod.")
            compose.onNodeWithText("Save changes").performClick()

            waitFor("The other uncle")
            compose.onNodeWithText("A laconic nod.").assertExists()
            val saved = runBlocking { app.words.observe(id).first() }!!
            assertEquals("Laid-back; casual; not intense.", saved.meaning)
            assertEquals("Middlemarch", saved.sourceTitle)
        }
    }

    @Test
    fun aMisspelledWordIsCorrectedAndNeverCollides() {
        val existing = add("halcyon")
        val id = runBlocking { app.words.add(NewWord("lakonick", emptyList(), note = "The uncle")) }!!
        open(Routes.word(id)).use {
            waitFor("No meaning yet")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Save changes")
            compose.onNodeWithContentDescription("Spelling").performTextReplacement("halcyon")
            waitFor("Open halcyon")
            // The table itself must refuse too, without a crash.
            assertEquals(Respelled.Taken(existing), runBlocking { app.words.respell(id, "Halcyon", emptyList()) })

            compose.onNodeWithContentDescription("Spelling").performTextReplacement("laconic")
            waitFor("Laid-back; casual; not intense.")
            compose.onNodeWithText("Laid-back; casual; not intense.").performScrollTo().performClick()
            compose.onNodeWithText("Save changes").performClick()

            waitFor("The uncle")
            waitGone("No meaning yet")
            val saved = runBlocking { app.words.observe(id).first() }!!
            assertEquals("laconic" to "Laid-back; casual; not intense.", saved.term to saved.meaning)
            assertEquals(false, saved.definitionPending)

            assertEquals(2, runBlocking { app.words.all.first() }.size)
        }
    }

    @Test
    fun editAsksBeforeDroppingChanges() {
        val id = add("laconic", note = "The uncle")
        open(Routes.word(id)).use {
            waitFor("Edit")
            compose.onNodeWithText("Edit").performClick()
            waitFor("Save changes")
            compose.onNodeWithContentDescription("Note").performScrollTo().performTextReplacement("Lost")
            Espresso.closeSoftKeyboard()
            Espresso.pressBack()
            waitFor("Discard your changes?")
            compose.onNodeWithText("Discard").performClick()
            waitFor("The uncle")
        }
    }

    @Test
    fun searchAndFiltersNarrowTheLibrary() {
        add("halcyon", "Emma")
        add("perfidy", "Dracula", "The count")
        val learning = add("susurrus", "Dracula", "Leaves in the churchyard")
        runBlocking { app.words.recordReview(learning, Rating.GOOD, ReviewKind.FLASHCARD) }
        open().use {
            waitFor("3 words")
            compose.onNodeWithText("2 due").assertExists()
            compose.onNodeWithContentDescription("Search and sort").performClick()
            compose.onNodeWithContentDescription("Search your words").performTextInput("churchyard")
            waitFor("1 of 3 words")
            compose.onNodeWithText("susurrus").assertExists()
            compose.onNodeWithContentDescription("Search your words").performTextReplacement("zzz")
            waitFor("No words fit")
            compose.onNodeWithText("Clear search and filters").performClick()
            waitFor("3 words")

            compose.onNodeWithText("All sources").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("Emma") and hasAnyAncestor(isPopup()), TIMEOUT)
            compose.onNode(hasText("Emma") and hasAnyAncestor(isPopup())).performClick()
            waitFor("1 of 3 words")
            compose.onNodeWithContentDescription("Close search").performClick()
            waitFor("3 words")

            compose.onNodeWithContentDescription("Search and sort").performClick()
            compose.onNodeWithText("All stages").performClick()
            compose.onNodeWithText("Learning").performClick()
            waitFor("1 of 3 words")
            compose.onNodeWithText("susurrus").assertExists()
        }
    }

    @Test
    fun speakingAWordNeverCrashes() {
        val id = add("halcyon")
        open(Routes.word(id)).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("Hear halcyon"), TIMEOUT)
            repeat(3) { compose.onNodeWithContentDescription("Hear halcyon").performSemanticsAction(SemanticsActions.OnClick) }
            compose.waitForIdle()
            compose.onNodeWithText("halcyon").assertExists()
        }
    }
}
