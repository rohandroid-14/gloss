package io.github.rohandroid14.gloss.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.rohandroid14.gloss.R

object GlossColors {
    val Cream = Color(0xFFFFFCF7)
    val Ink = Color(0xFF1A1718)
    val Lilac = Color(0xFFDAC9FB)
    val Pink = Color(0xFFF9E4F7)
    val Green = Color(0xFFCBEAB6)
    val Muted = Color(0xFF746D75)
}

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) =
    Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Figtree = FontFamily(
    figtree(FontWeight.Normal),
    figtree(FontWeight.SemiBold),
)
private val Caslon = FontFamily(Font(R.font.caslon))

object GlossType {
    val Body = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 23.sp)
    val Large = Body.copy(fontSize = 20.sp, lineHeight = 27.sp)
    val Small = Body.copy(fontSize = 14.sp, lineHeight = 19.sp)
    val Label = Small.copy(fontWeight = FontWeight.SemiBold)
    val Hero = TextStyle(fontFamily = Caslon, fontSize = 76.sp, lineHeight = 82.sp, letterSpacing = (-1).sp)
    val Title = TextStyle(fontFamily = Caslon, fontSize = 52.sp, lineHeight = 56.sp)
    val Word = TextStyle(fontFamily = Caslon, fontSize = 30.sp, lineHeight = 34.sp)
}

@Composable
fun GlossTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = GlossColors.Ink,
            onPrimary = Color.White,
            background = GlossColors.Cream,
            onBackground = GlossColors.Ink,
            surface = GlossColors.Cream,
            onSurface = GlossColors.Ink,
        ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides GlossColors.Ink,
            LocalTextStyle provides GlossType.Body,
            content = content,
        )
    }
}
