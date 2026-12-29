package io.github.rohandroid14.gloss.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Line icons in one stroke style. */
object GlossIcons {
    val Library = icon("M4 5c3-1 6-1 8 1 2-2 5-2 8-1v13c-3-1-6-1-8 1-2-2-5-2-8-1zM12 6v13")
    val Cards = icon("M6 7H14a2 2 0 0 1 2 2V19a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2zM8 3h10a2 2 0 0 1 2 2v12")
    val Quiz = icon("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7M12 16.6v.2")
    val Tracker = icon("M5 20v-7M12 20V4M19 20v-11")
    val Mic = icon("M12 3a3 3 0 0 1 3 3V11a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5 11a7 7 0 0 0 14 0M12 18v3")
    val Close = icon("M5 5l14 14M19 5L5 19")
    val Back = icon("M21 12H3M9 6l-6 6 6 6")

    val Forward = icon("M3 12h18M15 6l6 6-6 6")
    val Sound = icon("M4 9v6h4l5 4V5L8 9zM16 9a4 4 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11")
    val Search = icon("M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0M16 16l5 5")
    val Check = icon("M4 12l5 6L20 6")
    val Delete = icon("M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14")
    val Settings = icon("M4 7h9M17 7h3M4 17h3M11 17h9M13 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0M7 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0")
    val Undo = icon("M8 5L4 9l4 4M4 9h10a5 5 0 0 1 0 10H8")

    val Keyboard = icon("M4 6h16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM6 10h.1M10 10h.1M14 10h.1M18 10h.1M8 14h8")
    val Plus = icon("M12 5v14M5 12h14")
    val ChevronDown = icon("M6 9l6 6 6-6")

    private fun icon(path: String) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.7f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
