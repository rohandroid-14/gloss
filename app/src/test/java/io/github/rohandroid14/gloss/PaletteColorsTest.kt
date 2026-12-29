package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.ui.theme.BandColor
import io.github.rohandroid14.gloss.ui.theme.DarkPalette
import io.github.rohandroid14.gloss.ui.theme.LightPalette
import io.github.rohandroid14.gloss.ui.theme.PastelColors
import io.github.rohandroid14.gloss.ui.theme.asPastel
import io.github.rohandroid14.gloss.ui.theme.browseCardColor
import io.github.rohandroid14.gloss.ui.theme.inPalette
import io.github.rohandroid14.gloss.ui.theme.isWarm
import io.github.rohandroid14.gloss.ui.theme.quizBandColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteColorsTest {

    @Test
    fun isWarmMatchesExpectedColors() {
        val warm = setOf(BandColor.BEIGE, BandColor.APRICOT, BandColor.PEACH)
        for (band in BandColor.entries) {
            assertEquals("warm check for $band", band in warm, band.isWarm)
        }
    }

    @Test
    fun asPastelAndInPaletteMapEveryBandColor() {
        assertEquals(PastelColors.Lilac, BandColor.LILAC.asPastel())
        assertEquals(PastelColors.Pink, BandColor.PINK.asPastel())
        assertEquals(PastelColors.Green, BandColor.GREEN.asPastel())
        assertEquals(PastelColors.Sky, BandColor.SKY.asPastel())
        assertEquals(PastelColors.Slate, BandColor.SLATE.asPastel())
        assertEquals(PastelColors.Beige, BandColor.BEIGE.asPastel())
        assertEquals(PastelColors.Apricot, BandColor.APRICOT.asPastel())
        assertEquals(PastelColors.Peach, BandColor.PEACH.asPastel())

        for (band in BandColor.entries) {
            assertEquals(band.asPastel(), band.inPalette(LightPalette))
        }
        assertEquals(DarkPalette.sky, BandColor.SKY.inPalette(DarkPalette))
        assertEquals(DarkPalette.slate, BandColor.SLATE.inPalette(DarkPalette))
        assertEquals(DarkPalette.beige, BandColor.BEIGE.inPalette(DarkPalette))
        assertEquals(DarkPalette.apricot, BandColor.APRICOT.inPalette(DarkPalette))
        assertEquals(DarkPalette.peach, BandColor.PEACH.inPalette(DarkPalette))
    }

    @Test
    fun quizBandColorsFollowExactFiveTurnCycle() {
        assertEquals(listOf(BandColor.LILAC, BandColor.SKY, BandColor.PINK, BandColor.BEIGE), quizBandColors(1))
        assertEquals(listOf(BandColor.SKY, BandColor.SLATE, BandColor.LILAC, BandColor.PEACH), quizBandColors(2))
        assertEquals(listOf(BandColor.PINK, BandColor.LILAC, BandColor.SLATE, BandColor.APRICOT), quizBandColors(3))
        assertEquals(listOf(BandColor.SKY, BandColor.PINK, BandColor.LILAC, BandColor.SLATE), quizBandColors(4))
        assertEquals(listOf(BandColor.LILAC, BandColor.PEACH, BandColor.SKY, BandColor.BEIGE), quizBandColors(0))
        assertEquals(quizBandColors(0), quizBandColors(5))
    }

    @Test
    fun quizBandColorsHandleNegativeAndZeroTurns() {
        assertEquals(quizBandColors(4), quizBandColors(-1))
        assertEquals(quizBandColors(0), quizBandColors(-5))
        assertEquals(quizBandColors(1), quizBandColors(-4))
        assertEquals(quizBandColors(2), quizBandColors(-8))
    }

    @Test
    fun quizBandColorsNeverContainGreenAndAreCoolDominant() {
        var total = 0
        var cool = 0
        for (turn in -10..10) {
            val colors = quizBandColors(turn)
            assertEquals(4, colors.size)
            assertFalse("turn $turn must not contain GREEN", BandColor.GREEN in colors)
            assertEquals("turn $turn should have distinct bands", 4, colors.toSet().size)
            total += colors.size
            cool += colors.count { !it.isWarm }
        }
        assertTrue("expected cool-dominant ratio, got $cool/$total", cool * 2 > total)
    }

    @Test
    fun quizBandColorsHandleArbitraryCounts() {
        assertTrue(quizBandColors(1, 0).isEmpty())
        assertTrue(quizBandColors(1, -3).isEmpty())
        assertEquals(listOf(BandColor.LILAC, BandColor.SKY), quizBandColors(1, 2))
        val extended = quizBandColors(2, 6)
        assertEquals(6, extended.size)
        assertEquals(BandColor.SKY, extended[4])
        assertEquals(BandColor.SLATE, extended[5])
        assertFalse(BandColor.GREEN in extended)
    }

    @Test
    fun browseCardColorCycleConstraintsHoldEvenOnWrapAround() {
        val cycle = (0 until 9).map(::browseCardColor)
        val coolCount = cycle.count { !it.isWarm }
        val warmCount = cycle.count { it.isWarm }
        assertEquals(6, coolCount)
        assertEquals(3, warmCount)

        for (i in 0 until 9) {
            val current = cycle[i]
            val next = cycle[(i + 1) % 9]
            assertNotEquals("adjacent duplicate at $i", current, next)
            assertFalse("adjacent warm colors at $i", current.isWarm && next.isWarm)
        }

        assertEquals(browseCardColor(8), browseCardColor(-1))
        assertEquals(browseCardColor(0), browseCardColor(9))
        assertEquals(browseCardColor(0), browseCardColor(-9))
    }
}
