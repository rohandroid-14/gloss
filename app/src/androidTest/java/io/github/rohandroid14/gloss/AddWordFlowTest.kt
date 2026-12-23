package io.github.rohandroid14.gloss

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Generous, because a freshly started emulator is slow. */
private const val TIMEOUT = 30_000L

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
    }

    @Test
    fun typedWordIsLookedUpSavedAndListed() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasText("0 words"), TIMEOUT)
            compose.onNodeWithContentDescription("Add a word").performClick()
            compose.onNodeWithContentDescription("Word").performTextInput("lacon")
            compose.waitUntilAtLeastOneExists(hasText("laconic"), TIMEOUT)
            compose.onNodeWithText("laconic").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Save laconic"), TIMEOUT)
            compose.onNodeWithContentDescription("Source").performScrollTo().performTextInput("Middlemarch")
            compose.onNodeWithContentDescription("Note").performScrollTo().performTextInput("The uncle")
            compose.onNodeWithText("Save laconic").performClick()

            compose.waitUntilAtLeastOneExists(hasText("1 word"), TIMEOUT)
            compose.onNodeWithText("laconic").performClick()
            compose.waitUntilAtLeastOneExists(hasText("The uncle"), TIMEOUT)
            compose.onNodeWithText("Middlemarch").assertExists()
        }
    }
}
