package io.github.rohandroid14.gloss

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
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
import io.github.rohandroid14.gloss.widget.CardLayout
import io.github.rohandroid14.gloss.widget.DailyWordCard
import io.github.rohandroid14.gloss.widget.DailyWords
import io.github.rohandroid14.gloss.widget.MAX_BITMAP_WIDTH
import io.github.rohandroid14.gloss.widget.MAX_BODY_BITMAP_HEIGHT
import io.github.rohandroid14.gloss.widget.SectionHeights
import io.github.rohandroid14.gloss.widget.WidgetPalette
import io.github.rohandroid14.gloss.widget.WidgetStyle
import io.github.rohandroid14.gloss.widget.WidgetTextColor
import io.github.rohandroid14.gloss.widget.figtreeTextImage
import io.github.rohandroid14.gloss.widget.wordImage
import io.github.rohandroid14.gloss.widget.wordOfTheDay
import java.time.LocalDate
import kotlin.math.abs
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
    private fun render(
        word: Word?,
        width: Int,
        height: Int,
        fontScale: Float = 1f,
        style: WidgetStyle = WidgetStyle(),
    ): View {
        val context = app.createConfigurationContext(Configuration(app.resources.configuration).also { it.fontScale = fontScale })
        val content = runBlocking { GlanceRemoteViews().compose(context, DpSize(width.dp, height.dp)) { DailyWordCard(word, style) } }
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

    private fun drawToBitmap(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        instrumentation.runOnMainSync { view.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun dominantOpaqueColor(view: View): Int {
        val bitmap = drawToBitmap(view)
        return try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            pixels.maxBy { Color.alpha(it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun assertNearRgb(label: String, expectedWhite: Boolean, pixel: Int) {
        assertTrue("$label: pixel is visible (alpha=${Color.alpha(pixel)})", Color.alpha(pixel) >= 200)
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        if (expectedWhite) {
            assertTrue("$label: expected white, got rgb($r,$g,$b)", r >= 245 && g >= 245 && b >= 245)
        } else {
            assertTrue("$label: expected black, got rgb($r,$g,$b)", r <= 10 && g <= 10 && b <= 10)
        }
    }

    private fun View.all(): List<View> = listOf(this) + ((this as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { g.getChildAt(it).all() } } ?: emptyList())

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

                    val respelling = view.described("HAL-see-uhn")
                    assertNotNull("$case: respelling image is present", respelling)
                    val respellingSpot = IntArray(2).also { respelling!!.getLocationInWindow(it) }
                    assertTrue("$case: respelling is visible", respelling!!.width > 10 && respelling.height > 5)
                    assertTrue(
                        "$case: respelling is inside bounds",
                        respellingSpot[0] >= 0 && respellingSpot[1] >= 0 &&
                            respellingSpot[0] + respelling.width <= view.width &&
                            respellingSpot[1] < view.height &&
                            (height < 140 * fontScale || respellingSpot[1] + respelling.height <= view.height),
                    )

                    val definition = view.described(meaning)
                    assertNotNull("$case: definition image is present", definition)
                    val defSpot = IntArray(2).also { definition!!.getLocationInWindow(it) }
                    assertTrue("$case: definition is visible", definition!!.width > 20 && definition.height > 10)
                    assertTrue(
                        "$case: definition fits horizontally",
                        defSpot[0] >= 0 && defSpot[0] + definition.width <= view.width,
                    )

                    val mic = view.described("Add a word")
                    assertNotNull("$case: mic icon is present", mic)
                    val micSpot = IntArray(2).also { mic!!.getLocationInWindow(it) }
                    assertTrue(
                        "$case: mic icon is inside top-right header",
                        micSpot[0] >= view.width / 2 &&
                            micSpot[1] >= 0 &&
                            micSpot[0] + mic!!.width <= view.width &&
                            micSpot[1] + mic.height <= spot[1],
                    )
                    assertNull("$case: next word button is removed", view.described("Next word"))
                }
            }
        }
    }

    @Test
    fun headerAndFullWidthDefinitionAcrossSizes() {
        val meaning = "Calm, undisturbed, peaceful, serene; said of a time in the past that is remembered as happy and free of care."
        val halcyon = word("halcyon", meaning, listOf("/ˈhæl.si.ən/"))
        val density = app.resources.displayMetrics.density

        for ((width, height) in listOf(340 to 250, 220 to 160, 160 to 160)) {
            val view = render(halcyon, width, height)
            val title = view.described("Word of the day")
            val termImage = view.described("halcyon")
            val mic = view.described("Add a word")
            assertNotNull("$width x $height: title exists", title)
            assertNotNull("$width x $height: word exists", termImage)
            assertNotNull("$width x $height: mic exists", mic)
            assertTrue("$width x $height: title is visible", title!!.width > 0 && title.height > 0)
            assertTrue("$width x $height: title is strictly shorter than word", title.height < termImage!!.height)

            val titleSpot = IntArray(2).also { title.getLocationInWindow(it) }
            val termSpot = IntArray(2).also { termImage.getLocationInWindow(it) }
            val micSpot = IntArray(2).also { mic!!.getLocationInWindow(it) }
            assertTrue("$width x $height: title is above word", titleSpot[1] + title.height <= termSpot[1])
            assertTrue("$width x $height: mic is to the right of title", titleSpot[0] + title.width <= micSpot[0])
            assertNull("$width x $height: next word is absent", view.described("Next word"))
        }

        // Standard size definition spans full inner width (no bottom buttons stealing horizontal room).
        val standard = render(halcyon, 340, 250)
        val standardMeaning = standard.described(meaning)!!
        val innerPx = (340 - 2 * 20) * density
        assertTrue("definition spans full inner width: ${standardMeaning.width} vs $innerPx", standardMeaning.width > innerPx * 0.85f)

        // Small narrow sizes still show mic in top-right header and no Next button.
        for ((width, height) in listOf(140 to 160, 110 to 100)) {
            val small = render(halcyon, width, height)
            assertNull("$width x $height: title omitted when ultra-narrow", small.described("Word of the day"))
            assertNotNull("$width x $height: mic exists", small.described("Add a word"))
            assertNotNull("$width x $height: respelling exists", small.described("HAL-see-uhn"))
            assertNotNull("$width x $height: meaning exists", small.described(meaning))
            assertNull("$width x $height: next word is absent", small.described("Next word"))
        }
    }

    @Test
    fun emptyLibraryInvites() {
        val view = render(null, 340, 250)
        assertNotNull(view.described("Word of the day"))
        assertNotNull(view.described("Met a new word?"))
        assertNotNull(view.described("Tap to add it. A word from your library appears here every day."))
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
    fun figtreeTextImageHandlesNormalItalicEmptyAndLongText() {
        val normal = figtreeTextImage(app, "Calm, undisturbed, peaceful, serene.", 400, sp = 16f, italic = false)
        assertTrue("normal fits width", normal.width in 1..400)
        assertTrue("normal fits max height", normal.height in 1..MAX_BODY_BITMAP_HEIGHT)

        val plainShort = figtreeTextImage(app, "HAL-see-uhn", 400, sp = 13f, italic = false)
        val italicShort = figtreeTextImage(app, "HAL-see-uhn", 400, sp = 13f, italic = true)
        assertTrue("italic fits width", italicShort.width in 1..400)
        assertTrue("italic fits max height", italicShort.height in 1..MAX_BODY_BITMAP_HEIGHT)
        assertTrue("italic reserves overhang width", italicShort.width >= plainShort.width)

        for (italic in listOf(false, true)) {
            for (text in listOf("", "a")) {
                val bmp = figtreeTextImage(app, text, 120, sp = 14f, italic = italic)
                assertTrue("'$text' italic=$italic width valid", bmp.width in 1..120)
                assertTrue("'$text' italic=$italic height valid", bmp.height in 1..MAX_BODY_BITMAP_HEIGHT)
            }
        }

        val veryLong = "Calm, undisturbed, peaceful, serene; remembered as happy and free of care. ".repeat(120)
        val longBmp = figtreeTextImage(app, veryLong, 5000, sp = 16f, italic = false)
        assertTrue("clamps width to MAX_BITMAP_WIDTH", longBmp.width in 1..MAX_BITMAP_WIDTH)
        assertTrue("clamps height to MAX_BODY_BITMAP_HEIGHT", longBmp.height in 1..MAX_BODY_BITMAP_HEIGHT)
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
    fun customWidgetStyleRendersBackgroundAndTextColors() {
        val meaning = "Calm, undisturbed, peaceful, serene."
        val halcyon = word("halcyon", meaning, listOf("/ˈhæl.si.ən/"))
        val density = app.resources.displayMetrics.density
        val darkBg = WidgetPalette.darkColors.first().argb
        val darkBgAlt = WidgetPalette.darkColors.last().argb
        val lightBg = WidgetPalette.lightColors.first().argb
        val lightBgAlt = WidgetPalette.lightColors.last().argb

        val cases = listOf(
            Triple("dark + explicit white", WidgetStyle(darkBg, WidgetTextColor.WHITE), true),
            Triple("light + explicit black", WidgetStyle(lightBg, WidgetTextColor.BLACK), false),
            Triple("dark + auto contrast", WidgetStyle(darkBgAlt, null), true),
            Triple("light + auto contrast", WidgetStyle(lightBgAlt, null), false),
            Triple("dark + explicit black override", WidgetStyle(darkBg, WidgetTextColor.BLACK), false),
        )

        for ((label, style, expectWhiteText) in cases) {
            val view = render(halcyon, 340, 250, style = style)
            val cardBitmap = drawToBitmap(view)
            val bgPixel = try {
                cardBitmap.getPixel(view.width / 2, (4 * density).toInt().coerceAtLeast(1))
            } finally {
                cardBitmap.recycle()
            }
            assertEquals("$label: background color", style.backgroundArgb, bgPixel)

            val termImage = view.described("halcyon")
            val titleImage = view.described("Word of the day")
            val micIcon = view.described("Add a word")
            assertNotNull("$label: word present", termImage)
            assertNotNull("$label: title present", titleImage)
            assertNotNull("$label: mic present", micIcon)

            assertNearRgb("$label word", expectWhiteText, dominantOpaqueColor(termImage!!))
            assertNearRgb("$label title", expectWhiteText, dominantOpaqueColor(titleImage!!))
            assertNearRgb("$label mic icon", !expectWhiteText, dominantOpaqueColor(micIcon!!))
        }
    }

    @Test
    fun pickNewWordSwitchesAndPersistsForToday() = runBlocking {
        listOf("one", "two", "three").forEach { app.words.add(NewWord(it, entry(it))) }
        val words = app.words.all.first()
        val today = LocalDate.of(2026, 12, 23)
        val yesterday = today.minusDays(1)

        val yesterdaysWord = DailyWords(app).wordFor(yesterday, words)!!
        val initial = DailyWords(app).wordFor(today, words)!!

        val switched = DailyWords(app).pickNewWord(today, words)!!
        assertNotEquals("pickNewWord switches away from today's word", initial, switched)
        assertEquals("switched word persists across instances", switched, DailyWords(app).wordFor(today, words))
        assertEquals("yesterday's word is unchanged", yesterdaysWord, DailyWords(app).wordFor(yesterday, words))

        var current = switched
        repeat(5) {
            val next = DailyWords(app).pickNewWord(today, words)!!
            assertNotEquals(current, next)
            assertEquals(next, DailyWords(app).wordFor(today, words))
            current = next
        }
    }

    @Test
    fun shortOneLineMeaningIsVerticallyCenteredInSection4() {
        val shortMeaning = "Serene and calm."
        val halcyon = word("halcyon", shortMeaning, listOf("/ˈhæl.si.ən/"))
        val density = app.resources.displayMetrics.density

        for ((width, height) in listOf(340 to 250, 220 to 160)) {
            val view = render(halcyon, width, height)
            val termImage = checkNotNull(view.described("halcyon")) { "$width x $height: word exists" }
            val respellingImage = checkNotNull(view.described("HAL-see-uhn")) { "$width x $height: respelling exists" }
            val definition = checkNotNull(view.described(shortMeaning)) { "$width x $height: meaning exists" }

            val viewSpot = IntArray(2).also { view.getLocationInWindow(it) }
            val respellingSpot = IntArray(2).also { respellingImage.getLocationInWindow(it) }
            val defSpot = IntArray(2).also { definition.getLocationInWindow(it) }

            assertTrue(
                "$width x $height: meaning inside card bounds",
                defSpot[0] >= viewSpot[0] &&
                    defSpot[1] >= viewSpot[1] &&
                    defSpot[0] + definition.width <= viewSpot[0] + view.width &&
                    defSpot[1] + definition.height <= viewSpot[1] + view.height,
            )
            assertTrue(
                "$width x $height: meaning below respelling",
                respellingSpot[1] + respellingImage.height < defSpot[1],
            )

            val layout = CardLayout.of(DpSize(width.dp, height.dp), 1f)
            val meaningSp = if (layout.compact) 14f else 16f
            val sections = SectionHeights.compute(
                totalHeightDp = height.toFloat(),
                topPadding = layout.topPadding,
                bottomPadding = layout.bottomPadding,
                headerHeight = layout.headerHeight,
                wordImgHeightDp = termImage.height / density,
                respellingImgHeightDp = respellingImage.height / density,
                compact = layout.compact,
                fontScale = 1f,
                meaningSp = meaningSp,
            )
            val section4Top = viewSpot[1] + (
                layout.topPadding +
                    layout.headerHeight +
                    sections.wordBandDp +
                    sections.wordToRespellingGapDp +
                    sections.respellingBandDp +
                    sections.respellingToMeaningGapDp
                ) * density
            val section4Bottom = viewSpot[1] + view.height - layout.bottomPadding * density
            val topGap = defSpot[1] - section4Top
            val bottomGap = section4Bottom - (defSpot[1] + definition.height)
            assertTrue("$width x $height: positive top gap ($topGap)", topGap > 0f)
            assertTrue("$width x $height: positive bottom gap ($bottomGap)", bottomGap > 0f)
            assertTrue(
                "$width x $height: equal top/bottom gap in Section 4 (top=$topGap, bottom=$bottomGap)",
                abs(topGap - bottomGap) <= 4f * density,
            )
        }
    }
}
