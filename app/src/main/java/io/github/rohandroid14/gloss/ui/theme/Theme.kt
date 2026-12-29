package io.github.rohandroid14.gloss.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.rohandroid14.gloss.R

/** Text is always [ink] on [background], [surface] or any band colour, and [onInk] on [ink]. */
data class Palette(
    val background: Color,
    val surface: Color,
    val ink: Color,
    val onInk: Color,
    val muted: Color,
    val lilac: Color,
    val pink: Color,
    val green: Color,
    val red: Color,
    val confirmGreen: Color,
    val sky: Color,
    val slate: Color,
    val beige: Color,
    val apricot: Color,
    val peach: Color,
)

/** True pastel block fills that keep dark `#1A1718` ink contrast in both light and dark modes. */
object PastelColors {
    val Lilac = Color(0xFFDAC9FB)
    val Pink = Color(0xFFF9E4F7)
    val Green = Color(0xFFCBEAB6)
    val Sky = Color(0xFFABCDEC)
    val Slate = Color(0xFF89919C)
    val Beige = Color(0xFFF5EEE4)
    val Apricot = Color(0xFFE8B580)
    val Peach = Color(0xFFF3B5A0)
}

val LightPalette = Palette(
    background = Color(0xFFFFFCF7),
    surface = Color.White,
    ink = Color(0xFF1A1718),
    onInk = Color.White,
    muted = Color(0xFF6B646C),
    lilac = Color(0xFFDAC9FB),
    pink = Color(0xFFF9E4F7),
    green = Color(0xFFCBEAB6),
    red = Color(0xFFF4B6B6),
    confirmGreen = Color(0xFF8CE07A),
    sky = Color(0xFFABCDEC),
    slate = Color(0xFF89919C),
    beige = Color(0xFFF5EEE4),
    apricot = Color(0xFFE8B580),
    peach = Color(0xFFF3B5A0),
)

val DarkPalette = Palette(
    background = Color(0xFF171517),
    surface = Color(0xFF242124),
    ink = Color(0xFFF7F2EC),
    onInk = Color(0xFF1A1718),
    muted = Color(0xFFB5ACB5),
    lilac = Color(0xFF46386B),
    pink = Color(0xFF52364F),
    green = Color(0xFF2E4A28),
    red = Color(0xFF7D2E34),
    confirmGreen = Color(0xFF1B6E2D),
    sky = Color(0xFF2F4A63),
    slate = Color(0xFF3E4550),
    beige = Color(0xFF4D453B),
    apricot = Color(0xFF664A2D),
    peach = Color(0xFF6B4339),
)

private val LocalPalette = staticCompositionLocalOf { LightPalette }

object Gloss {
    val colors: Palette
        @Composable @ReadOnlyComposable get() = LocalPalette.current
}

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) =
    Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Figtree = FontFamily(figtree(FontWeight.Normal), figtree(FontWeight.SemiBold))
private val Caslon = FontFamily(Font(R.font.caslon))

object GlossType {
    val Body = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 23.sp)
    val Large = Body.copy(fontSize = 20.sp, lineHeight = 27.sp)
    val Small = Body.copy(fontSize = 14.sp, lineHeight = 19.sp)
    val Label = Small.copy(fontWeight = FontWeight.SemiBold)
    val Hero = TextStyle(fontFamily = Caslon, fontSize = 76.sp, lineHeight = 82.sp, letterSpacing = (-1).sp)
    val Title = TextStyle(fontFamily = Caslon, fontSize = 52.sp, lineHeight = 56.sp)
    val Heading = TextStyle(fontFamily = Caslon, fontSize = 40.sp, lineHeight = 45.sp)
    val Word = TextStyle(fontFamily = Caslon, fontSize = 30.sp, lineHeight = 34.sp)
    val LetterMark = TextStyle(fontFamily = Caslon, fontSize = 18.sp, lineHeight = 20.sp)
}

// For the few ready-made parts: buttons in dialogs, and menus.
private val GlossTypography = Typography(bodyLarge = GlossType.Body, bodyMedium = GlossType.Body, labelLarge = GlossType.Body)

@Composable
fun GlossTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val palette = if (dark) DarkPalette else LightPalette
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = palette.ink,
            onPrimary = palette.onInk,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.background,
            onSurface = palette.ink,
            onSurfaceVariant = palette.muted,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surface,
            outline = palette.ink,
        ),
        typography = GlossTypography,
    ) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalContentColor provides palette.ink,
            LocalTextStyle provides GlossType.Body,
            content = content,
        )
    }
}

private val PastelPalette = LightPalette.copy(surface = Color.White.copy(alpha = 0.85f))

/** Forces crisp dark ink on a true pastel fill even when the app is in dark mode. */
@Composable
fun PastelSurface(color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.background(color)) {
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = LightPalette.ink,
                onPrimary = LightPalette.onInk,
                background = color,
                onBackground = LightPalette.ink,
                surface = color,
                onSurface = LightPalette.ink,
                onSurfaceVariant = LightPalette.muted,
                surfaceContainer = LightPalette.surface,
                surfaceContainerHigh = LightPalette.surface,
                outline = LightPalette.ink,
            ),
            typography = GlossTypography,
        ) {
            CompositionLocalProvider(
                LocalPalette provides PastelPalette,
                LocalContentColor provides LightPalette.ink,
                LocalTextStyle provides GlossType.Body,
                content = content,
            )
        }
    }
}
