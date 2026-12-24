package io.github.rohandroid14.gloss

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rohandroid14.gloss.ui.components.Dock
import io.github.rohandroid14.gloss.ui.components.Tab
import io.github.rohandroid14.gloss.ui.edit.PlainField
import io.github.rohandroid14.gloss.ui.theme.GlossTheme
import io.github.rohandroid14.gloss.ui.theme.GlossType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FieldAndDockTest {
    @get:Rule
    val compose = createComposeRule()

    /** Like a slow phone: the screen hands each text back only after the next letters were typed. */
    @Test
    fun quickTypingLosesNoLetters() {
        compose.setContent {
            var value by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            GlossTheme {
                PlainField(value, { text -> scope.launch { delay(100); value = text } }, "", "Word", GlossType.Body)
            }
        }
        compose.mainClock.autoAdvance = false
        for (letter in "countenance") {
            compose.onNodeWithContentDescription("Word").performTextInput(letter.toString())
            compose.mainClock.advanceTimeBy(40)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Word").assertTextContains("countenance")
    }

    @Test
    fun everyTabFitsANarrowScreen() {
        compose.setContent { GlossTheme { Dock(Tab.Library, {}, {}, Modifier.width(320.dp)) } }
        val mic = compose.onNodeWithContentDescription("Add a word").getUnclippedBoundsInRoot()
        for (tab in Tab.entries) {
            val node = compose.onNodeWithContentDescription(tab.label)
            node.assertWidthIsAtLeast(48.dp)
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("${tab.label} $bounds", bounds.left >= 0.dp && bounds.right <= 320.dp)
            assertTrue("${tab.label} is under the microphone", bounds.right <= mic.left + 4.dp || bounds.left >= mic.right - 4.dp)
        }
    }
}
