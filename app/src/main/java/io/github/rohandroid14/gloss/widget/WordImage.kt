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

/**
 * Draws text in the app's serif font, because the home screen cannot load fonts from an app.
 * The text is as large as fits, up to [maxSp], in one line if that stays readable and in two if not.
 * It is drawn in white, to be tinted for light or dark mode.
 */
fun wordImage(context: Context, text: String, maxWidth: Int, maxHeight: Int, maxSp: Float): Bitmap {
    val density = context.resources.displayMetrics.density
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.caslon)
        color = Color.WHITE
    }

    fun fitting(sizes: IntProgression, lines: Int): StaticLayout? = sizes.firstNotNullOfOrNull { dp ->
        paint.textSize = dp * density
        StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .build()
            .takeIf { it.lineCount <= lines && it.height <= maxHeight }
    }

    val largest = (maxSp * context.resources.configuration.fontScale).toInt()
    // A phrase can be divided at a space, but a single word is split only when it would become too small to read.
    val smallestLine = if (text.any(Char::isWhitespace)) 24 else 14
    val layout = fitting(largest downTo minOf(smallestLine, largest), lines = 1)
        ?: fitting(largest downTo SMALLEST, lines = 2)
        ?: fitting(SMALLEST downTo 1, lines = 3)
        ?: StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth).setMaxLines(1).build()
    val width = (0 until layout.lineCount).maxOf { ceil(layout.getLineMax(it)).toInt() }.coerceIn(1, maxWidth)
    return createBitmap(width, maxOf(1, layout.height)).also { layout.draw(Canvas(it)) }
}

private const val SMALLEST = 12
