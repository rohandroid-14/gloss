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

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AddWordFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    /** Runs against the debug app's own database, which is separate from an installed release. */
    @Before
    fun emptyLibrary() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GlossApp
        app.getDatabasePath("gloss.db").takeIf { it.exists() }?.let {
            android.database.sqlite.SQLiteDatabase.openDatabase(it.path, null, 0).use { db -> db.delete("word", null, null) }
        }
    }

    @Test
    fun typedWordIsLookedUpSavedAndListed() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasText("0 words"), 10_000)
            compose.onNodeWithContentDescription("Add a word").performClick()
            compose.onNodeWithContentDescription("Word").performTextInput("lacon")
            compose.waitUntilAtLeastOneExists(hasText("laconic"), 10_000)
            compose.onNodeWithText("laconic").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Save laconic"), 5_000)
            compose.onNodeWithContentDescription("Source").performScrollTo().performTextInput("Middlemarch")
            compose.onNodeWithContentDescription("Note").performScrollTo().performTextInput("The uncle")
            compose.onNodeWithText("Save laconic").performClick()

            compose.waitUntilAtLeastOneExists(hasText("1 word"), 5_000)
            compose.onNodeWithText("laconic").performClick()
            compose.waitUntilAtLeastOneExists(hasText("The uncle"), 5_000)
            compose.onNodeWithText("Middlemarch").assertExists()
        }
    }
}
