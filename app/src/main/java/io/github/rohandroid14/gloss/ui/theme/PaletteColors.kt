package io.github.rohandroid14.gloss.ui.theme

import androidx.compose.ui.graphics.Color

enum class BandColor {
    LILAC,
    PINK,
    GREEN,
    SKY,
    SLATE,
    BEIGE,
    APRICOT,
    PEACH,
}

val BandColor.isWarm: Boolean
    get() = this == BandColor.BEIGE || this == BandColor.APRICOT || this == BandColor.PEACH

fun BandColor.inPalette(palette: Palette): Color = when (this) {
    BandColor.LILAC -> palette.lilac
    BandColor.PINK -> palette.pink
    BandColor.GREEN -> palette.green
    BandColor.SKY -> palette.sky
    BandColor.SLATE -> palette.slate
    BandColor.BEIGE -> palette.beige
    BandColor.APRICOT -> palette.apricot
    BandColor.PEACH -> palette.peach
}

fun BandColor.asPastel(): Color = when (this) {
    BandColor.LILAC -> PastelColors.Lilac
    BandColor.PINK -> PastelColors.Pink
    BandColor.GREEN -> PastelColors.Green
    BandColor.SKY -> PastelColors.Sky
    BandColor.SLATE -> PastelColors.Slate
    BandColor.BEIGE -> PastelColors.Beige
    BandColor.APRICOT -> PastelColors.Apricot
    BandColor.PEACH -> PastelColors.Peach
}

private val BrowseCycle = listOf(
    BandColor.LILAC,
    BandColor.SKY,
    BandColor.PINK,
    BandColor.PEACH,
    BandColor.GREEN,
    BandColor.SLATE,
    BandColor.BEIGE,
    BandColor.SKY,
    BandColor.APRICOT,
)

/** Cool-dominant 5-turn cycle for quiz option bands. Never uses [BandColor.GREEN] (reserved for correct answers). */
fun quizBandColors(turn: Int, count: Int = 4): List<BandColor> {
    val target = count.coerceAtLeast(0)
    if (target == 0) return emptyList()
    val cycle = when (Math.floorMod(turn, 5)) {
        1 -> listOf(BandColor.LILAC, BandColor.SKY, BandColor.PINK, BandColor.BEIGE)
        2 -> listOf(BandColor.SKY, BandColor.SLATE, BandColor.LILAC, BandColor.PEACH)
        3 -> listOf(BandColor.PINK, BandColor.LILAC, BandColor.SLATE, BandColor.APRICOT)
        4 -> listOf(BandColor.SKY, BandColor.PINK, BandColor.LILAC, BandColor.SLATE)
        else -> listOf(BandColor.LILAC, BandColor.PEACH, BandColor.SKY, BandColor.BEIGE)
    }
    if (target <= cycle.size) return cycle.take(target)
    return List(target) { i -> cycle[i % cycle.size] }
}

/** Cool-dominant 9-step cycle for browse flashcards with no adjacent duplicate or adjacent warm colors. */
fun browseCardColor(index: Int): BandColor = BrowseCycle[Math.floorMod(index, BrowseCycle.size)]
