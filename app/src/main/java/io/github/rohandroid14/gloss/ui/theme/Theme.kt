package io.github.rohandroid14.gloss.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.rohandroid14.gloss.R

/** Text is always [ink] on [background], [surface], [lilac], [pink] or [green], and [onInk] on [ink]. */
data class Palette(
    val background: Color,
    val surface: Color,
    val ink: Color,
    val onInk: Color,
    val muted: Color,
    val lilac: Color,
    val pink: Color,
    val green: Color,
)

val LightPalette = Palette(
    background = Color(0xFFFFFCF7),
    surface = Color.White,
    ink = Color(0xFF1A1718),
    onInk = Color.White,
    muted = Color(0xFF6B646C),
    lilac = Color(0xFFDAC9FB),
    pink = Color(0xFFF9E4F7),
    green = Color(0xFFCBEAB6),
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
}

@Composable
fun GlossTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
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
        // For the few ready-made parts: buttons in dialogs, and menus.
        typography = Typography(bodyLarge = GlossType.Body, bodyMedium = GlossType.Body, labelLarge = GlossType.Body),
    ) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalContentColor provides palette.ink,
            LocalTextStyle provides GlossType.Body,
            content = content,
        )
    }
}
