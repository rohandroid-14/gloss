package io.github.rohandroid14.gloss.ui.add

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.ui.theme.Gloss
import kotlin.math.PI
import kotlin.math.sin

/** Swing of each line in the approved drawing, from top to bottom. */
private val swings = floatArrayOf(20f, 50f, 90f, 120f, 90f, 50f, 20f)

/** The line drawing of a voice. At rest it matches the design; while listening it moves with the sound. */
@Composable
fun SoundWaves(hearing: Hearing, modifier: Modifier = Modifier) {
    val ink = Gloss.colors.ink
    val path = remember { Path() }
    val target = when (hearing) {
        is Hearing.Listening -> 0.4f + hearing.level * 0.6f
        Hearing.Starting -> 0.3f
        else -> 1f
    }
    val strength by animateFloatAsState(target, tween(140), label = "loudness")
    // Only runs while listening, so a still screen costs no battery.
    val phase = if (hearing is Hearing.Listening) {
        rememberInfiniteTransition(label = "waves")
            .animateFloat(0f, 2 * PI.toFloat(), infiniteRepeatable(tween(2_600, easing = LinearEasing)), label = "phase")
    } else null

    Canvas(modifier) {
        // Drawn on the mock-up's 390 x 270 grid.
        val x = size.width / 390f
        val y = size.height / 230f
        swings.forEachIndexed { i, swing ->
            val base = 70f + i * 17f
            val drift = phase?.let { sin(it.value + i * 0.7f) * 0.15f } ?: 0f
            val a = swing * strength * (1f + drift)
            path.rewind()
            path.moveTo(-10f * x, base * y)
            path.cubicTo(90f * x, (base - a) * y, 150f * x, (base + a) * y, 200f * x, base * y)
            path.cubicTo(250f * x, (base - a) * y, 320f * x, (base - a) * y, 410f * x, base * y)
            drawPath(path, ink, style = Stroke(1.5.dp.toPx()))
        }
        val grow = if (hearing.active) 0.86f + strength * 0.2f else 1f
        val oval = Size(84f * x * grow, 116f * x * grow)
        val center = Offset(196f * x, 121f * y)
        rotate(-10f, center) {
            drawOval(ink, Offset(center.x - oval.width / 2, center.y - oval.height / 2), oval)
        }
    }
}
