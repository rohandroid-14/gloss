package io.github.rohandroid14.gloss

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Generous, because a freshly started emulator is slow. */
private const val TIMEOUT = 30_000L

/** Adding by typing, through the whole app. Voice is covered with a fake recognizer in AddByVoiceTest. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AddWordFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    /** Runs against the debug app's own database, which is separate from an installed release. */
    @Before
    fun emptyLibrary() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GlossApp
        app.database.clearAllTables()
        // Otherwise the phone may cover the app with its question about downloading English.
        app.getSharedPreferences("speech", Context.MODE_PRIVATE).edit(commit = true) { putBoolean("download_offered", true) }
    }

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), TIMEOUT)

    private fun openAndType(word: String) {
        waitFor("0 words")
        compose.onNodeWithContentDescription("Add a word").performClick()
        waitFor("Type or spell instead")
        compose.onNodeWithText("Type or spell instead").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Word"), TIMEOUT)
        compose.onNodeWithContentDescription("Word").performTextInput(word)
    }

    @Test
    fun typedWordIsLookedUpSavedAndListed() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndType("lacon")
            waitFor("laconic")
            compose.onNodeWithText("laconic").performClick()
            waitFor("Save laconic")
            compose.onNodeWithContentDescription("Source").performScrollTo().performTextInput("Middlemarch")
            compose.onNodeWithContentDescription("Note").performScrollTo().performTextInput("The uncle")
            compose.onNodeWithText("Save laconic").performClick()

            waitFor("1 word")
            compose.onNodeWithText("laconic").performClick()
            waitFor("The uncle")
            compose.onNodeWithText("Middlemarch").assertExists()
        }
    }

    @Test
    fun anotherMeaningCanBeChosen() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndType("laconic")
            waitFor("Save laconic")
            compose.onNodeWithText("Laid-back; casual; not intense.").performScrollTo().performClick()
            compose.onNodeWithText("Save laconic").performClick()

            waitFor("1 word")
            compose.onNodeWithText("Laid-back; casual; not intense.").assertExists()
        }
    }

    @Test
    fun unknownWordIsSavedWithoutAMeaning() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndType("zzqflib")
            waitFor("Look up “zzqflib” online")
            compose.onNodeWithText("Look up “zzqflib” online").performClick()
            waitFor("Save anyway")
            compose.onNodeWithText("Save anyway").performClick()

            waitFor("1 word")
            compose.onNodeWithText("zzqflib").performClick()
            waitFor("No meaning yet")
        }
    }

    @Test
    fun backAsksBeforeDroppingAWord() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndType("laconic")
            waitFor("Save laconic")
            Espresso.closeSoftKeyboard()
            Espresso.pressBack()
            waitFor("Leave without saving laconic?")
            compose.onNodeWithText("Keep editing").performClick()
            compose.onNodeWithText("Save laconic").assertExists()
            Espresso.pressBack()
            waitFor("Discard")
            compose.onNodeWithText("Discard").performClick()
            waitFor("0 words")
        }
    }

    @Test
    fun nothingIsLostWhenThePhoneTurns() {
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            openAndType("laconic")
            waitFor("Save laconic")
            compose.onNodeWithText("Laid-back; casual; not intense.").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Note").performScrollTo().performTextInput("The uncle")
            screen.recreate()
            waitFor("The uncle")
            compose.onNode(hasText("Laid-back; casual; not intense.") and isSelectable()).assertIsSelected()
            compose.onNodeWithText("Save laconic").assertExists()
        }
    }
}
