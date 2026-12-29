package io.github.rohandroid14.gloss.ui.add

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.ui.theme.Gloss
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Relative swing of each wavy string from top to bottom. */
private val baseSwings = floatArrayOf(0.22f, 0.45f, 0.78f, 1.0f, 0.78f, 0.45f, 0.22f)

/** Seven calm, flowing ink strings. Animates only while listening so a still screen costs no battery. */
@Composable
fun SoundWaves(hearing: Hearing, modifier: Modifier = Modifier) {
    val ink = Gloss.colors.ink.copy(alpha = 0.92f)
    val path = remember { Path() }
    var waveTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(hearing.active) {
        if (!hearing.active) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSeconds = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    waveTime += dtSeconds * 1.45f
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    Canvas(modifier) {
        val steps = 48
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        val baseAmp = 10.dp.toPx()
        val time = waveTime
        for (i in baseSwings.indices) {
            val yBase = size.height * (0.28f + i * 0.078f)
            val lineAmp = baseSwings[i] * baseAmp
            path.rewind()
            for (s in 0..steps) {
                val p = s.toFloat() / steps
                val x = p * size.width
                val env = exp(-((p - 0.5f) / 0.34f).pow(2))
                val h1 = sin(p * PI.toFloat() * 3.4f - time * 1.45f + i * 0.55f)
                val h2 = 0.45f * sin(p * PI.toFloat() * 6.2f + time * 2.1f - i * 0.35f)
                val h3 = 0.18f * cos(p * PI.toFloat() * 10.0f - time * 3.0f + i * 0.8f)
                val y = yBase + (h1 + h2 + h3) * lineAmp * (0.35f + 0.65f * env)
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, ink, style = stroke)
        }
    }
}
