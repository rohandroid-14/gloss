package io.github.rohandroid14.gloss

import androidx.compose.ui.graphics.toArgb
import io.github.rohandroid14.gloss.ui.theme.DarkPalette
import io.github.rohandroid14.gloss.ui.theme.LightPalette
import io.github.rohandroid14.gloss.widget.WidgetPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPaletteTest {

    @Test
    fun darkColorsMatchDarkPaletteExactly() {
        val expected = listOf(
            DarkPalette.lilac.toArgb(),
            DarkPalette.pink.toArgb(),
            DarkPalette.green.toArgb(),
            DarkPalette.sky.toArgb(),
            DarkPalette.slate.toArgb(),
            DarkPalette.beige.toArgb(),
            DarkPalette.apricot.toArgb(),
            DarkPalette.peach.toArgb(),
            DarkPalette.background.toArgb(),
        )
        assertEquals(9, WidgetPalette.darkColors.size)
        assertEquals(expected, WidgetPalette.darkColors.map { it.argb })
        assertTrue(WidgetPalette.darkColors.all { it.isDark })
    }

    @Test
    fun lightColorsMatchLightPaletteExactly() {
        val expected = listOf(
            LightPalette.lilac.toArgb(),
            LightPalette.pink.toArgb(),
            LightPalette.green.toArgb(),
            LightPalette.sky.toArgb(),
            LightPalette.slate.toArgb(),
            LightPalette.beige.toArgb(),
            LightPalette.apricot.toArgb(),
            LightPalette.peach.toArgb(),
            LightPalette.background.toArgb(),
        )
        assertEquals(9, WidgetPalette.lightColors.size)
        assertEquals(expected, WidgetPalette.lightColors.map { it.argb })
        assertTrue(WidgetPalette.lightColors.none { it.isDark })
    }

    @Test
    fun allColorsHaveNoDuplicateArgbValues() {
        assertEquals(18, WidgetPalette.allColors.size)
        assertEquals(WidgetPalette.allColors.size, WidgetPalette.allColors.map { it.argb }.toSet().size)
    }

    @Test
    fun isDarkBackgroundReflectsPaletteCategory() {
        for (option in WidgetPalette.darkColors) {
            assertTrue("expected dark for ${option.name}", WidgetPalette.isDarkBackground(option.argb))
        }
        for (option in WidgetPalette.lightColors) {
            assertFalse("expected light for ${option.name}", WidgetPalette.isDarkBackground(option.argb))
        }
        assertFalse(WidgetPalette.isDarkBackground(0xFF123456.toInt()))
    }

    @Test
    fun validArgbMatchesAllColors() {
        assertEquals(WidgetPalette.allColors.map { it.argb }.toSet(), WidgetPalette.validArgb)
    }
}
