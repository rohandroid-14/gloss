package io.github.rohandroid14.gloss.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.text.LineBreaker
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import androidx.core.graphics.createBitmap
import io.github.rohandroid14.gloss.R
import kotlin.math.ceil

/**
 * Draws text in the app's serif font, because the home screen cannot load fonts from an app.
 * The text is as large as fits, up to [maxSp], in one line if that stays readable and in two if not.
 * It is drawn in white, to be tinted for light or dark mode.
 */
fun wordImage(context: Context, text: String, maxWidth: Int, maxHeight: Int, maxSp: Float): Bitmap {
    val metrics = context.resources.displayMetrics
    fun px(sp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.caslon)
        color = Color.WHITE
    }

    fun fitting(sizes: IntProgression, lines: Int): StaticLayout? = sizes.firstNotNullOfOrNull { sp ->
        paint.textSize = px(sp.toFloat())
        StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .build()
            .takeIf { it.lineCount <= lines && it.height <= maxHeight }
    }

    val largest = maxSp.toInt()
    val layout = fitting(largest downTo minOf(READABLE_SP, largest), lines = 1)
        ?: fitting(largest downTo SMALLEST_SP, lines = 2)
        ?: fitting(SMALLEST_SP downTo 1, lines = 3)
        ?: StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth).setMaxLines(1).build()
    val width = (0 until layout.lineCount).maxOf { ceil(layout.getLineMax(it)).toInt() }.coerceIn(1, maxWidth)
    return createBitmap(width, maxOf(1, layout.height)).also { layout.draw(Canvas(it)) }
}

private const val READABLE_SP = 24
private const val SMALLEST_SP = 12
