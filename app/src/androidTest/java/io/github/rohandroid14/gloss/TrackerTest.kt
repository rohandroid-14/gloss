package io.github.rohandroid14.gloss

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.domain.Stats
import io.github.rohandroid14.gloss.domain.stats
import io.github.rohandroid14.gloss.ui.theme.GlossTheme
import io.github.rohandroid14.gloss.ui.tracker.Tracker
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TIMEOUT = 30_000L

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TrackerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GlossApp

    @Before
    fun emptyLibrary() = app.database.clearAllTables()

    private fun at(text: String) = LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Seen on Wednesday 23 December 2026. */
    private fun sample(): Stats {
        val days = listOf("2026-12-23", "2026-12-22", "2026-12-22", "2026-12-21", "2026-12-20", "2026-11-02")
        val words = days.mapIndexed { i, day ->
            Word(
                i + 1L, "w$i", "w$i", addedAt = at("${day}T12:00"), schedule = Schedule(0),
                sourceTitle = if (i < 4) "Middlemarch" else "", sourceType = if (i == 4) SourceType.PODCAST else SourceType.BOOK,
            )
        }
        return stats(words, emptyList(), at("2026-12-23T18:00"), ZoneOffset.UTC, DayOfWeek.MONDAY)
    }

    private fun show(stats: Stats?, fontScale: Float = 1f, onAdd: () -> Unit = {}) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            GlossTheme { Tracker(stats, onAdd, PaddingValues()) }
        }
    }

    @Test
    fun readsEveryChartAloud() {
        show(sample())
        compose.onNodeWithText("4 day streak").assertExists()
        compose.onNodeWithText("words added this week").assertExists()
        compose.onNodeWithContentDescription("Tuesday 22 December, 2 words").assertExists()
        compose.onNodeWithContentDescription("Thursday 24 December, still to come").assertExists()
        compose.onNodeWithContentDescription(
            "Calendar of the last 12 weeks. 6 words added on 5 of 80 days. Most on Tuesday 22 December, 2 words.",
        ).assertExists()
        compose.onNodeWithText("4\u00A0from books, 1\u00A0from a podcast, 1\u00A0without a source").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun switchesBetweenDaysWeeksAndMonths() {
        show(sample())
        compose.onNodeWithText("Days").assertIsSelected()
        compose.onNodeWithText("Weeks").performScrollTo().performClick()
        compose.onNodeWithText("words added in the last 8 weeks").assertExists()
        compose.onNodeWithContentDescription("Week from 21 December, 4 words").assertExists()
        compose.onNodeWithText("Months").performScrollTo().performClick()
        compose.onNodeWithText("words added in the last 12 months").assertExists()
        compose.onNodeWithContentDescription("November 2026, 1 word").assertExists()
    }

    @Test
    fun everythingCanBeReachedAtDoubleFontSize() {
        show(sample(), fontScale = 2f)
        compose.onNodeWithText("Months").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Middlemarch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun emptyLibraryInvitesToAdd() {
        var added = false
        show(stats(emptyList(), emptyList(), at("2026-12-23T18:00"), ZoneOffset.UTC, DayOfWeek.MONDAY)) { added = true }
        compose.onNodeWithText("Nothing to count yet").assertExists()
        compose.onNodeWithText("Add a word").performScrollTo().performClick()
        assertTrue(added)
    }

    @Test
    fun followsTheLibraryWhileOpen() {
        ActivityScenario.launch<MainActivity>(MainActivity.intent(app, "tracker")).use {
            compose.waitUntilAtLeastOneExists(hasText("Nothing to count yet"), TIMEOUT)
            runBlocking { app.words.add(NewWord("halcyon", emptyList())) }
            compose.waitUntilAtLeastOneExists(hasText("word added this week"), TIMEOUT)
            compose.onNodeWithText("1 day streak").assertExists()
        }
    }
}
