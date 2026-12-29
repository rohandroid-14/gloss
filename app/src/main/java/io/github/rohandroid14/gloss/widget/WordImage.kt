package io.github.rohandroid14.gloss.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.text.LineBreaker
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import io.github.rohandroid14.gloss.R
import kotlin.math.ceil

internal data class RenderedWord(val bitmap: Bitmap, val sp: Float)

/**
 * Draws text in the app's serif font, because the home screen cannot load fonts from an app.
 * The text is as large as fits, up to [maxSp], in one line if that stays readable and in two if not
 * (or strictly one line when [singleLineOnly] is true).
 * It is drawn in white, to be tinted for light or dark mode.
 */
fun wordImage(
    context: Context,
    text: String,
    maxWidth: Int,
    maxHeight: Int,
    maxSp: Float,
    singleLineOnly: Boolean = false,
    renderDensity: Float = context.resources.displayMetrics.density,
): Bitmap = renderWordImage(context, text, maxWidth, maxHeight, maxSp, singleLineOnly, renderDensity).bitmap

internal fun renderWordImage(
    context: Context,
    text: String,
    maxWidth: Int,
    maxHeight: Int,
    maxSp: Float,
    singleLineOnly: Boolean = false,
    renderDensity: Float = context.resources.displayMetrics.density,
    trimVertical: Boolean = true,
): RenderedWord {
    val density = renderDensity.coerceAtLeast(0.5f)
    val fontScale = context.resources.configuration.fontScale
    val safeFontScale = fontScale.coerceAtLeast(0.5f)
    val safeWidth = maxWidth.coerceIn(1, MAX_BITMAP_WIDTH)
    val safeHeight = maxHeight.coerceIn(1, MAX_BITMAP_HEIGHT)
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.caslon)
        color = Color.WHITE
    }

    var chosenDp: Int? = null
    fun fitting(sizes: IntProgression, lines: Int): StaticLayout? = sizes.firstNotNullOfOrNull { dp ->
        paint.textSize = dp * density
        StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .build()
            .takeIf { it.lineCount <= lines && it.height <= safeHeight }
            ?.also { chosenDp = dp }
    }

    val largest = maxOf(1, (maxSp * fontScale).toInt())
    val layout = if (singleLineOnly) {
        fitting(largest downTo 1, lines = 1)
            ?: StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
                .setIncludePad(false)
                .setMaxLines(1)
                .build()
    } else {
        // A phrase can be divided at a space, but a single word is split only when it would become too small to read.
        val smallestLine = if (text.any(Char::isWhitespace)) 24 else 14
        fitting(largest downTo minOf(smallestLine, largest), lines = 1)
            ?: fitting(largest downTo SMALLEST, lines = 2)
            ?: fitting(SMALLEST downTo 1, lines = 3)
            ?: StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth).setMaxLines(1).build()
    }
    val chosenSp = chosenDp?.let { it / safeFontScale } ?: (paint.textSize / (density * safeFontScale))
    val width = (0 until layout.lineCount).maxOf { ceil(layout.getLineMax(it)).toInt() }.coerceIn(1, safeWidth)
    val raw = createBitmap(width, layout.height.coerceIn(1, safeHeight)).also { layout.draw(Canvas(it)) }
    val bitmap = if (trimVertical) {
        trimVerticalTransparent(raw, marginPx = ceil(density).toInt().coerceIn(1, 2))
    } else {
        raw
    }
    return RenderedWord(bitmap, chosenSp)
}

internal fun trimVerticalTransparent(bitmap: Bitmap, marginPx: Int): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return bitmap

    val row = IntArray(width)
    fun rowHasVisiblePixel(y: Int): Boolean {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        for (x in 0 until width) {
            if ((row[x] ushr 24) != 0) return true
        }
        return false
    }

    var top = -1
    for (y in 0 until height) {
        if (rowHasVisiblePixel(y)) {
            top = y
            break
        }
    }
    if (top < 0) return bitmap

    var bottom = top
    for (y in (height - 1) downTo (top + 1)) {
        if (rowHasVisiblePixel(y)) {
            bottom = y
            break
        }
    }

    val safeMargin = marginPx.coerceAtLeast(0)
    val cropTop = (top - safeMargin).coerceAtLeast(0)
    val cropBottom = (bottom + safeMargin).coerceAtMost(height - 1)
    if (cropTop == 0 && cropBottom == height - 1) return bitmap

    val cropped = Bitmap.createBitmap(bitmap, 0, cropTop, width, cropBottom - cropTop + 1)
    if (cropped !== bitmap) bitmap.recycle()
    return cropped
}

/**
 * Draws body text in the app's Figtree font, optionally slanted for phonetic respellings.
 * It is drawn in white, to be tinted for light or dark mode.
 */
fun figtreeTextImage(
    context: Context,
    text: String,
    maxWidth: Int,
    sp: Float,
    italic: Boolean = false,
    renderDensity: Float = context.resources.displayMetrics.density,
): Bitmap {
    val density = renderDensity.coerceAtLeast(0.5f)
    val safeWidth = maxWidth.coerceIn(1, MAX_BITMAP_WIDTH)
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.figtree)
        color = Color.WHITE
        textSize = (sp * context.resources.configuration.fontScale * density).coerceAtLeast(1f)
        if (italic) textSkewX = -0.20f
    }
    val italicPad = if (italic) ceil(paint.textSize * 0.25f).toInt() else 0
    val layoutWidth = (safeWidth - italicPad).coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, layoutWidth)
        .setIncludePad(false)
        .setLineSpacing(2f * density, 1f)
        .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
        .build()
    val drawnWidth = (0 until layout.lineCount).maxOfOrNull { ceil(layout.getLineMax(it)).toInt() } ?: 1
    val width = (drawnWidth + italicPad).coerceIn(1, safeWidth)
    val height = layout.height.coerceIn(1, MAX_BODY_BITMAP_HEIGHT)
    return createBitmap(width, height).also { layout.draw(Canvas(it)) }
}

private const val SMALLEST = 12
internal const val MAX_BITMAP_WIDTH = 960
internal const val MAX_BITMAP_HEIGHT = 320
internal const val MAX_BODY_BITMAP_HEIGHT = 1200
