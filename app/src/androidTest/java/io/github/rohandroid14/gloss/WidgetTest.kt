package io.github.rohandroid14.gloss

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.widget.DailyWordCard
import io.github.rohandroid14.gloss.widget.DailyWords
import io.github.rohandroid14.gloss.widget.wordImage
import io.github.rohandroid14.gloss.widget.wordOfTheDay
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(AndroidJUnit4::class)
class WidgetTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as GlossApp

    @Before
    fun emptyLibrary() {
        app.database.clearAllTables()
        app.getSharedPreferences("daily-word", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun entry(meaning: String, ipa: List<String> = emptyList()) =
        listOf(DictionaryEntry("noun", ipa = ipa, senses = listOf(Sense(meaning))))

    private fun word(term: String, meaning: String, ipa: List<String> = emptyList()) =
        Word(5, term, term, entry(meaning, ipa), addedAt = 1, schedule = Schedule(0))

    /** Lays the widget out as a home screen would, and returns its views. */
    private fun render(word: Word?, width: Int, height: Int, fontScale: Float = 1f): View {
        val context = app.createConfigurationContext(Configuration(app.resources.configuration).also { it.fontScale = fontScale })
        val content = runBlocking { GlanceRemoteViews().compose(context, DpSize(width.dp, height.dp)) { DailyWordCard(word) } }
        lateinit var view: View
        instrumentation.runOnMainSync {
            val density = context.resources.displayMetrics.density
            val parent = FrameLayout(context)
            view = content.remoteViews.apply(context, parent)
            parent.addView(view)
            val w = (width * density).toInt()
            val h = (height * density).toInt()
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            parent.layout(0, 0, w, h)
        }
        return view
    }

    private fun View.all(): List<View> = listOf(this) + ((this as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { g.getChildAt(it).all() } } ?: emptyList())

    private fun View.texts() = all().filterIsInstance<TextView>().map { "${it.text}" }

    private fun View.described(text: String) = all().find { it.contentDescription == text }

    @Test
    fun showsWordAndMeaningAtEverySize() {
        val meaning = "Calm, undisturbed, peaceful, serene; said of a time in the past that is remembered as happy and free of care."
        val ipa = listOf("/ˈhæl.si.ən/")
        for (term in listOf("halcyon", "floccinaucinihilipilification", "in flagrante delicto")) {
            for ((width, height) in listOf(110 to 100, 130 to 180, 160 to 160, 250 to 110, 340 to 250, 380 to 420)) {
                for (fontScale in listOf(1f, 2f)) {
                    val case = "$term at $width x $height, font $fontScale"
                    val view = render(word(term, meaning, ipa), width, height, fontScale)
                    val image = view.described(term)
                    assertNotNull(case, image)
                    val spot = IntArray(2).also { image!!.getLocationInWindow(it) }
                    assertTrue("$case: word is inside", spot[0] >= 0 && spot[1] >= 0 && spot[0] + image!!.width <= view.width && spot[1] + image.height <= view.height)
                    assertTrue("$case: word is visible", image!!.width > 20 && image.height > 10)

                    val respelling = view.all().filterIsInstance<TextView>().find { it.text.toString() == "HAL-see-uhn" }
                    assertNotNull("$case: respelling is present", respelling)
                    val respellingSpot = IntArray(2).also { respelling!!.getLocationInWindow(it) }
                    assertTrue(
                        "$case: respelling is inside bounds",
                        respellingSpot[0] >= 0 && respellingSpot[1] >= 0 &&
                            respellingSpot[0] + respelling!!.width <= view.width &&
                            respellingSpot[1] < view.height &&
                            (fontScale > 1f && height < 140 * fontScale || respellingSpot[1] + respelling.height <= view.height),
                    )

                    val text = view.all().filterIsInstance<TextView>().find { it.text.startsWith("Calm") }
                    assertNotNull("$case: meaning is present", text)
                    assertEquals("$case: meaning is not truncated", meaning, text!!.text.toString())
                    assertTrue("$case: meaning is not cut off", text.layout.getLineBottom(text.layout.lineCount - 1) <= text.height)
                }
            }
        }
    }

    @Test
    fun largerSizesOfferMore() {
        val halcyon = word("halcyon", "calm", listOf("/ˈhæl.si.ən/"))
        val large = render(halcyon, 340, 250)
        val title = large.described("Word of the day")
        val termImage = large.described("halcyon")
        assertNotNull("stylized title exists", title)
        assertNotNull("word image exists", termImage)
        assertTrue("title is visible", title!!.width > 0 && title.height > 0)
        assertTrue("title is strictly shorter than word", title.height < termImage!!.height)
        assertTrue("HAL-see-uhn" in large.texts() && "calm" in large.texts())
        assertTrue(large.described("Add a word")!!.width > 0)
        assertTrue(large.described("Next word")!!.width > 0)

        val small = render(halcyon, 140, 160)
        assertNull(small.described("Word of the day"))
        assertTrue("calm" in small.texts())
        assertNull(small.described("Add a word"))
        assertNotNull(small.described("Next word"))
    }

    @Test
    fun emptyLibraryInvites() {
        val view = render(null, 340, 250)
        assertNotNull(view.described("Met a new word?"))
        assertTrue(view.texts().any { it.startsWith("Tap to add it.") })
        assertNotNull(view.described("Add a word"))
        assertNull(view.described("Next word"))
    }

    @Test
    fun drawnWordFitsItsBox() {
        for (text in listOf("a", "halcyon", "pneumonoultramicroscopicsilicovolcanoconiosis", "in flagrante delicto", "Übermensch")) {
            for ((width, height) in listOf(60 to 30, 300 to 90, 900 to 200)) {
                val image = wordImage(app, text, width, height, 58f)
                assertTrue("$text in $width x $height: ${image.width} x ${image.height}", image.width <= width && image.height <= height)
            }
        }
    }

    @Test
    fun longWordShrinksInsteadOfBreaking() {
        val density = app.resources.displayMetrics.density
        for (fontScale in listOf(1f, 2f)) {
            val context = app.createConfigurationContext(Configuration(app.resources.configuration).also { it.fontScale = fontScale })
            val image = wordImage(context, "perspicacious", (148 * density).toInt(), (120 * density).toInt(), 40f)
            assertTrue("one line at font $fontScale: ${image.height / density} dp high", image.height < 45 * density)
        }
    }

    @Test
    fun sameWordAllDayAndAcrossRestarts() = runBlocking {
        assertNull(app.wordOfTheDay())
        app.words.add(NewWord("pending", emptyList()))
        assertNull(app.wordOfTheDay())
        listOf("one", "two", "three").forEach { app.words.add(NewWord(it, entry(it))) }
        val words = app.words.all.first()
        val today = LocalDate.of(2026, 12, 23)
        val chosen = DailyWords(app).wordFor(today, words)!!
        assertEquals(chosen, DailyWords(app).wordFor(today, words))
        assertNotEquals(chosen, DailyWords(app).wordFor(today.plusDays(1), words))
        assertEquals(chosen, DailyWords(app).wordFor(today, words))
        val rest = words - chosen
        assertNotEquals(chosen, DailyWords(app).wordFor(today, rest))
    }

    @Test
    fun advanceCyclesThroughAllWordsWithoutChangingPastDays() = runBlocking {
        app.words.add(NewWord("pending", emptyList()))
        listOf("alpha", "beta", "gamma").forEach { app.words.add(NewWord(it, entry(it))) }
        val words = app.words.all.first()
        val daily = DailyWords(app)
        val yesterday = LocalDate.of(2026, 12, 22)
        val today = LocalDate.of(2026, 12, 23)

        val yesterdaysWord = daily.wordFor(yesterday, words)!!
        val first = daily.wordFor(today, words)!!
        val visited = mutableListOf(first.term)

        repeat(3) {
            val next = daily.advance(today, words)!!
            assertEquals(next, daily.wordFor(today, words))
            assertEquals("past day stays unchanged", yesterdaysWord, daily.wordFor(yesterday, words))
            visited += next.term
        }

        assertEquals(setOf("alpha", "beta", "gamma"), visited.take(3).toSet())
        assertEquals("wraps back to the first word", first.term, visited.last())
    }
}
