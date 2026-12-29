package io.github.rohandroid14.gloss

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.DailyPick
import io.github.rohandroid14.gloss.domain.DailyWord
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.widget.CardLayout
import io.github.rohandroid14.gloss.widget.SectionHeights
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyWordTest {
    private val today = LocalDate.of(2026, 12, 23)

    private fun word(id: Long, memorized: Boolean = false, pending: Boolean = false) = Word(
        id, "w$id", "w$id", addedAt = id, definitionPending = pending,
        schedule = if (memorized) Schedule(0, intervalDays = 30, lastReviewedAt = 1) else Schedule(0),
    )

    private fun words(ids: LongRange) = ids.map { word(it) }

    private fun List<DailyPick>.on(day: LocalDate) = find { it.day == day }?.wordId

    /** The words shown on [days] days in a row. */
    private fun run(words: List<Word>, days: Int, start: List<DailyPick> = emptyList()): List<Long> {
        var history = start
        return (0L until days).map { day ->
            history = DailyWord.choose(history, words, today.plusDays(day))
            history.on(today.plusDays(day))!!
        }
    }

    @Test
    fun nothingToShow() {
        assertEquals(emptyList<DailyPick>(), DailyWord.choose(emptyList(), emptyList(), today))
        assertEquals(emptyList<DailyPick>(), DailyWord.choose(emptyList(), listOf(word(1, pending = true)), today))
    }

    @Test
    fun staysAllDayWhateverHappensToOtherWords() {
        val before = DailyWord.choose(emptyList(), words(1L..20), today)
        val chosen = before.on(today)!!
        assertEquals(before, DailyWord.choose(before, words(1L..500), today))
        assertEquals(before, DailyWord.choose(before, listOf(word(chosen)), today))
        assertEquals(before, DailyWord.choose(before, listOf(word(chosen, memorized = true), word(99)), today))
    }

    @Test
    fun deletedWordIsReplacedOnceAndNotByYesterdays() {
        val history = listOf(DailyPick(today.minusDays(1), 1), DailyPick(today, 2))
        val after = DailyWord.choose(history, listOf(word(1), word(3)), today)
        assertEquals(3L, after.on(today))
        assertEquals(after, DailyWord.choose(after, listOf(word(1), word(2), word(3)), today))
    }

    @Test
    fun wordThatWasDeletedFromAnEmptyLibraryLeavesNothing() {
        assertEquals(null, DailyWord.choose(listOf(DailyPick(today, 2)), emptyList(), today).on(today))
    }

    @Test
    fun showsEveryWordBeforeRepeatingOne() {
        val shown = run(words(1L..30), 90)
        assertEquals(30, shown.take(30).toSet().size)
        assertTrue(shown.zipWithNext().all { (a, b) -> a != b })
        assertNotEquals("the order looks random", shown.take(30), (1L..30).toList())
    }

    @Test
    fun twoWordsAlternateAndOneRepeats() {
        assertTrue(run(words(1L..2), 10).zipWithNext().all { (a, b) -> a != b })
        assertEquals(List(5) { 1L }, run(words(1L..1), 5))
    }

    @Test
    fun prefersWordsNotYetMemorized() {
        val library = (1L..10).map { word(it, memorized = it > 3) }
        assertTrue(run(library, 30).all { it <= 3 })
        assertTrue("memorized words fill in when nothing else is left", run(library.drop(3), 7).toSet().size == 7)
        // With a single unmemorized word, not repeating it on the next day comes first.
        val shown = run(library.drop(2), 6)
        assertTrue(shown.zipWithNext().all { (a, b) -> a != b })
        assertEquals(3, shown.count { it == 3L })
    }

    @Test
    fun neverShowsAPendingWord() {
        assertTrue(run((1L..6).map { word(it, pending = it % 2 == 0L) }, 20).all { it % 2 == 1L })
    }

    @Test
    fun goingBackADayShowsThatDaysWordAgain() {
        val library = words(1L..10)
        val first = DailyWord.choose(emptyList(), library, today)
        val next = DailyWord.choose(first, library, today.plusDays(1))
        assertEquals(next, DailyWord.choose(next, library, today)) // Travelling west across midnight.
        assertNotEquals(next.on(today), next.on(today.plusDays(1)))
    }

    @Test
    fun historyDoesNotGrowForever() {
        var history = emptyList<DailyPick>()
        repeat(1000) { history = DailyWord.choose(history, words(1L..5), today.plusDays(it.toLong())) }
        assertEquals(400, history.size)
    }

    @Test
    fun pickAnotherEmptyOrPendingReturnsNoPickForTodayAndPreservesPastDays() {
        val past = DailyPick(today.minusDays(1), 10)
        val history = listOf(past, DailyPick(today, 20))
        assertEquals(listOf(past), DailyWord.pickAnother(history, emptyList(), today, Random(1)))
        assertEquals(listOf(past), DailyWord.pickAnother(history, listOf(word(1, pending = true)), today, Random(1)))
    }

    @Test
    fun pickAnotherWithSingleUsableWordKeepsThatWord() {
        val library = listOf(word(7), word(8, pending = true))
        val initial = listOf(DailyPick(today, 7))
        val after = DailyWord.pickAnother(initial, library, today, Random(1))
        assertEquals(7L, after.on(today))
    }

    @Test
    fun pickAnotherAlwaysSwitchesWithMultipleUsableWords() {
        val library = words(1L..5)
        val random = Random(42)
        var history = DailyWord.choose(emptyList(), library, today)
        var prevId = history.on(today)!!
        repeat(50) {
            history = DailyWord.pickAnother(history, library, today, random)
            val nextId = history.on(today)!!
            assertNotEquals("tap ${it + 1} must switch away from $prevId", prevId, nextId)
            prevId = nextId
        }
    }

    @Test
    fun pickAnotherPreservesPastDaysAndCapsHistoryAt400() {
        val past = (1L..410L).map { DailyPick(today.minusDays(it), it) }
        val library = words(1L..3)
        val after = DailyWord.pickAnother(past + DailyPick(today, 1), library, today, Random(7))
        assertEquals(400, after.size)
        assertNotEquals(1L, after.on(today))
        assertEquals(1L, after.on(today.minusDays(1)))
        assertEquals(399L, after.on(today.minusDays(399)))
        assertEquals(null, after.on(today.minusDays(400)))
    }

    @Test
    fun cardLayoutKeepsTitleStrictlySmallerThanWord() {
        for ((width, height) in listOf(110 to 100, 140 to 160, 150 to 160, 220 to 160, 250 to 110, 340 to 250, 380 to 420)) {
            for (scale in listOf(1f, 2f)) {
                val layout = CardLayout.of(DpSize(width.dp, height.dp), scale)
                assertTrue("$width x $height @ $scale: header visible", layout.header)
                assertEquals("$width x $height @ $scale: header matches mic", layout.micSize, layout.headerHeight)
                assertEquals("$width x $height @ $scale: header gap is zero", 0, layout.headerGap)
                assertEquals("$width x $height @ $scale: symmetric top/bottom padding", layout.topPadding, layout.bottomPadding)
                assertTrue("$width x $height @ $scale: title < word", layout.titleSp < layout.wordSp - 1f)
                assertTrue("$width x $height @ $scale: title >= 10sp", layout.titleSp >= 10f)
            }
        }
        val standard = CardLayout.of(DpSize(340.dp, 250.dp), 1f)
        assertEquals(58f, standard.wordSp, 0.01f)
        assertEquals(33f, standard.titleSp, 0.01f)
        assertEquals(40, standard.micSize)
        assertEquals(28, standard.markWidth)
        assertEquals(40, standard.headerHeight)
        assertEquals(0, standard.headerGap)
        assertEquals(20, standard.horizontalPadding)
        assertEquals(12, standard.topPadding)
        assertEquals(12, standard.bottomPadding)

        val medium = CardLayout.of(DpSize(220.dp, 160.dp), 1f)
        assertEquals(33.6f, medium.wordSp, 0.01f)
        assertEquals(24.192f, medium.titleSp, 0.01f)
        assertEquals(34, medium.micSize)
        assertEquals(24, medium.markWidth)
        assertEquals(34, medium.headerHeight)
        assertEquals(0, medium.headerGap)
        assertEquals(14, medium.horizontalPadding)
        assertEquals(8, medium.topPadding)
        assertEquals(8, medium.bottomPadding)

        val compact = CardLayout.of(DpSize(150.dp, 160.dp), 1f)
        assertTrue(compact.label)
        assertEquals(28, compact.micSize)
        assertEquals(20, compact.markWidth)
        assertEquals(28, compact.headerHeight)
        assertEquals(0, compact.headerGap)
        assertEquals(14, compact.horizontalPadding)
        assertEquals(8, compact.topPadding)
        assertEquals(8, compact.bottomPadding)

        val tiny = CardLayout.of(DpSize(110.dp, 100.dp), 1f)
        assertTrue(!tiny.label)
        assertEquals(28, tiny.headerHeight)
        assertEquals(0, tiny.headerGap)
        assertEquals(12, tiny.horizontalPadding)
        assertEquals(6, tiny.topPadding)
        assertEquals(6, tiny.bottomPadding)

        assertTrue(!CardLayout.of(DpSize(140.dp, 160.dp), 1f).label)
    }

    @Test
    fun sectionHeightsProportionalSplitAtStandardAndMediumSizes() {
        val standardLayout = CardLayout.of(DpSize(340.dp, 250.dp), 1f)
        val standard = SectionHeights.compute(
            totalHeightDp = 250f,
            topPadding = standardLayout.topPadding,
            bottomPadding = standardLayout.bottomPadding,
            headerHeight = standardLayout.headerHeight,
            wordImgHeightDp = 50f,
            respellingImgHeightDp = 17f,
            compact = standardLayout.compact,
            fontScale = 1f,
            meaningSp = 16f,
        )
        val standardBody = 250f - standardLayout.topPadding - standardLayout.bottomPadding - standardLayout.headerHeight
        val standardAvail = standardBody - standard.wordToRespellingGapDp - standard.respellingToMeaningGapDp
        assertFalse(standard.scrollRespelling)
        assertEquals(6f, standard.wordToRespellingGapDp, 0.01f)
        assertEquals(2f, standard.respellingToMeaningGapDp, 0.01f)
        assertTrue(standard.wordToRespellingGapDp > standard.respellingToMeaningGapDp)
        assertEquals(standardAvail * (30f / 80f), standard.wordBandDp, 0.01f)
        assertEquals(standardAvail * (10f / 80f), standard.respellingBandDp, 0.01f)
        assertEquals(standardAvail * (40f / 80f), standard.meaningBandDp, 0.01f)
        assertEquals(
            standardBody,
            standard.wordBandDp + standard.wordToRespellingGapDp + standard.respellingBandDp +
                standard.respellingToMeaningGapDp + standard.meaningBandDp,
            0.01f,
        )

        val mediumLayout = CardLayout.of(DpSize(220.dp, 160.dp), 1f)
        val mediumBody = 160f - mediumLayout.topPadding - mediumLayout.bottomPadding - mediumLayout.headerHeight
        val mediumExact = SectionHeights.compute(
            totalHeightDp = 160f,
            topPadding = mediumLayout.topPadding,
            bottomPadding = mediumLayout.bottomPadding,
            headerHeight = mediumLayout.headerHeight,
            wordImgHeightDp = 30f,
            respellingImgHeightDp = 12f,
            compact = mediumLayout.compact,
            fontScale = 1f,
            meaningSp = 16f,
        )
        val mediumAvail = mediumBody - mediumExact.wordToRespellingGapDp - mediumExact.respellingToMeaningGapDp
        assertFalse(mediumExact.scrollRespelling)
        assertTrue(mediumExact.wordToRespellingGapDp > mediumExact.respellingToMeaningGapDp)
        assertEquals(mediumAvail * (30f / 80f), mediumExact.wordBandDp, 0.01f)
        assertEquals(mediumAvail * (10f / 80f), mediumExact.respellingBandDp, 0.01f)
        assertEquals(mediumAvail * (40f / 80f), mediumExact.meaningBandDp, 0.01f)

        // When respelling slightly exceeds 10% ideal band, it borrows from word slack so meaning keeps its full 40%.
        val mediumBorrowed = SectionHeights.compute(
            totalHeightDp = 160f,
            topPadding = mediumLayout.topPadding,
            bottomPadding = mediumLayout.bottomPadding,
            headerHeight = mediumLayout.headerHeight,
            wordImgHeightDp = 32f,
            respellingImgHeightDp = 16f,
            compact = mediumLayout.compact,
            fontScale = 1f,
            meaningSp = 16f,
        )
        assertFalse(mediumBorrowed.scrollRespelling)
        assertEquals(16f, mediumBorrowed.respellingBandDp, 0.01f)
        assertEquals(mediumAvail * (40f / 80f), mediumBorrowed.meaningBandDp, 0.01f)
        assertTrue(mediumBorrowed.wordBandDp >= 32f)
    }

    @Test
    fun sectionHeightsCompactSmallestFitsTwoMeaningLinesWithoutClipping() {
        val layout = CardLayout.of(DpSize(250.dp, 130.dp), 1f)
        val respellingHeight = 16f
        val wordHeight = 25f
        val sections = SectionHeights.compute(
            totalHeightDp = 130f,
            topPadding = layout.topPadding,
            bottomPadding = layout.bottomPadding,
            headerHeight = layout.headerHeight,
            wordImgHeightDp = wordHeight,
            respellingImgHeightDp = respellingHeight,
            compact = layout.compact,
            fontScale = 1f,
            meaningSp = 14f,
        )
        assertFalse(sections.scrollRespelling)
        assertTrue("gap 2->3 strictly larger than gap 3->4", sections.wordToRespellingGapDp > sections.respellingToMeaningGapDp)
        assertTrue("respelling band never clips pronunciation", sections.respellingBandDp >= respellingHeight)
        assertTrue("word band never clips word", sections.wordBandDp >= wordHeight)
        assertTrue("meaning band fits at least 2 lines of 14sp text: ${sections.meaningBandDp}", sections.meaningBandDp >= 38f)
    }

    @Test
    fun sectionHeightsUltraCrampedFallsBackToScrollingRespelling() {
        val layout = CardLayout.of(DpSize(250.dp, 110.dp), 2f)
        val bodyHeight = 110f - layout.topPadding - layout.bottomPadding - layout.headerHeight
        val sections = SectionHeights.compute(
            totalHeightDp = 110f,
            topPadding = layout.topPadding,
            bottomPadding = layout.bottomPadding,
            headerHeight = layout.headerHeight,
            wordImgHeightDp = 28f,
            respellingImgHeightDp = 30f,
            compact = layout.compact,
            fontScale = 2f,
            meaningSp = 14f,
        )
        assertTrue(sections.scrollRespelling)
        assertEquals(0f, sections.wordToRespellingGapDp, 0.01f)
        assertEquals(0f, sections.respellingBandDp, 0.01f)
        assertEquals(1f, sections.respellingToMeaningGapDp, 0.01f)
        assertEquals(28f, sections.wordBandDp, 0.01f)
        assertTrue(sections.meaningBandDp >= 12f)
        assertEquals(
            bodyHeight,
            sections.wordBandDp + sections.respellingToMeaningGapDp + sections.meaningBandDp,
            0.01f,
        )
    }

    @Test
    fun sectionHeightsWithoutIpaProducesBalancedWordAndMeaningBands() {
        for ((width, height, wordImgHeight) in listOf(Triple(340, 250, 50f), Triple(250, 130, 25f))) {
            val layout = CardLayout.of(DpSize(width.dp, height.dp), 1f)
            val meaningSp = if (layout.compact) 14f else 16f
            val bodyHeight = height - layout.topPadding - layout.bottomPadding - layout.headerHeight.toFloat()
            val sections = SectionHeights.compute(
                totalHeightDp = height.toFloat(),
                topPadding = layout.topPadding,
                bottomPadding = layout.bottomPadding,
                headerHeight = layout.headerHeight,
                wordImgHeightDp = wordImgHeight,
                respellingImgHeightDp = 0f,
                compact = layout.compact,
                fontScale = 1f,
                meaningSp = meaningSp,
            )
            val expectedGap = if (layout.compact) 2f else 4f
            val available = bodyHeight - expectedGap
            assertFalse("$width x $height: no scrollRespelling without IPA", sections.scrollRespelling)
            assertEquals("$width x $height: no word->respelling gap", 0f, sections.wordToRespellingGapDp, 0.01f)
            assertEquals("$width x $height: no respelling band", 0f, sections.respellingBandDp, 0.01f)
            assertEquals("$width x $height: word->meaning gap", expectedGap, sections.respellingToMeaningGapDp, 0.01f)
            assertEquals("$width x $height: balanced word band", available * (35f / 80f), sections.wordBandDp, 0.01f)
            assertEquals("$width x $height: balanced meaning band", available * (45f / 80f), sections.meaningBandDp, 0.01f)
            assertTrue("$width x $height: word fits", sections.wordBandDp >= wordImgHeight)
            assertTrue("$width x $height: meaning larger than word", sections.meaningBandDp > sections.wordBandDp)
        }
    }
}
