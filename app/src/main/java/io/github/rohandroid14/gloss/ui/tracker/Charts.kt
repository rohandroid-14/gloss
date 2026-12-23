package io.github.rohandroid14.gloss.ui.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rohandroid14.gloss.domain.Added
import io.github.rohandroid14.gloss.domain.Span
import io.github.rohandroid14.gloss.domain.heatLevel
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val barsHeight = 66.dp
private val fullDate: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEEE d MMMM")
private val shortDate: DateTimeFormatter get() = DateTimeFormatter.ofPattern("d MMMM")
private val monthAndYear: DateTimeFormatter get() = DateTimeFormatter.ofPattern("MMMM yyyy")

/** Bars for [added]. Tapping a bar shows its number; a screen reader reads every bar. */
@Composable
internal fun AddedChart(added: List<Added>, span: Span, today: LocalDate) {
    var tapped by remember(span) { mutableStateOf<Int?>(null) }
    val most = added.maxOf { it.count }.coerceAtLeast(4) // One word should not look like a record.
    Row(
        Modifier.fillMaxWidth().pointerInput(added.size) {
            detectTapGestures { tap ->
                val index = (tap.x / size.width * added.size).toInt().coerceIn(added.indices)
                tapped = index.takeIf { it != tapped }
            }
        },
        horizontalArrangement = Arrangement.spacedBy(if (span == Span.MONTHS) 5.dp else 9.dp),
    ) {
        added.forEachIndexed { index, bar ->
            val current = today >= bar.from && today < bar.until
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = describe(bar, span, today) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(20.dp), contentAlignment = Alignment.BottomCenter) {
                    if (index == tapped) ChartLabel("${bar.count}", bold = true)
                }
                Box(Modifier.fillMaxWidth().height(barsHeight), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height(maxOf(1.5.dp, barsHeight * (bar.count.toFloat() / most)))
                            .background(Gloss.colors.ink),
                    )
                }
                Spacer(Modifier.height(5.dp))
                label(bar, span, isFirst = index == 0).forEach { ChartLabel(it, bold = current) }
            }
        }
    }
}

/** Shrinks to the width of its bar, so labels never run into each other at large font sizes. */
@Composable
private fun ChartLabel(text: String, bold: Boolean) = BasicText(
    text,
    style = GlossType.Small.copy(
        color = Gloss.colors.ink,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        lineHeight = 16.sp,
    ),
    maxLines = 1,
    softWrap = false,
    autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 14.sp),
)

private fun label(bar: Added, span: Span, isFirst: Boolean): List<String> {
    val locale = Locale.getDefault()
    return when (span) {
        Span.DAYS -> listOf(bar.from.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale))
        Span.MONTHS -> listOf(bar.from.month.getDisplayName(TextStyle.NARROW_STANDALONE, locale))
        // The month is named where it changes. The empty line keeps all labels equally tall.
        Span.WEEKS -> listOf(
            "${bar.from.dayOfMonth}",
            if (isFirst || bar.from.dayOfMonth <= 7) bar.from.month.getDisplayName(TextStyle.SHORT, locale) else "",
        )
    }
}

private fun describe(bar: Added, span: Span, today: LocalDate): String {
    val period = when (span) {
        Span.DAYS -> bar.from.format(fullDate)
        Span.WEEKS -> "Week from ${bar.from.format(shortDate)}"
        Span.MONTHS -> bar.from.format(monthAndYear)
    }
    return if (bar.from > today) "$period, still to come" else "$period, ${bar.count} ${words(bar.count)}"
}

/** One column per week. Tapping a day shows its date and number. */
@Composable
internal fun Heatmap(weeks: List<List<Added>>, today: LocalDate) {
    var tapped by remember(weeks) { mutableStateOf<Added?>(null) }
    Text(
        tapped?.let { "${it.from.format(fullDate)}: ${it.count} ${words(it.count)}" } ?: "Last ${weeks.size} weeks",
    )
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = describe(weeks, today) }
            .pointerInput(weeks) {
                detectTapGestures { tap ->
                    val week = (tap.x / size.width * weeks.size).toInt().coerceIn(weeks.indices)
                    val day = (tap.y / size.height * 7).toInt().coerceIn(0..6)
                    tapped = weeks[week][day].takeIf { it.from <= today && it != tapped }
                }
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        weeks.forEach { week ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { day ->
                    // Days still to come keep their place but are not drawn.
                    val shade = if (day.from > today) 0f else shades[heatLevel(day.count)]
                    Box(Modifier.fillMaxWidth().aspectRatio(1.6f).background(Gloss.colors.ink.copy(alpha = shade)))
                }
            }
        }
    }
    Row(
        Modifier.padding(top = 12.dp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("0", "1", "2–3", "4+").forEachIndexed { level, label ->
            Box(Modifier.size(width = 22.dp, height = 14.dp).background(Gloss.colors.ink.copy(alpha = shades[level])))
            Text(label, Modifier.padding(end = 8.dp), style = GlossType.Small, maxLines = 1)
        }
    }
}

private val shades = listOf(0.1f, 0.35f, 0.65f, 1f)

private fun describe(weeks: List<List<Added>>, today: LocalDate): String {
    val days = weeks.flatten().filter { it.from <= today }
    val total = days.sumOf { it.count }
    if (total == 0) return "Calendar of the last ${weeks.size} weeks. No words added."
    val active = days.count { it.count > 0 }
    val best = days.maxBy { it.count }
    return "Calendar of the last ${weeks.size} weeks. $total ${words(total)} added on $active of ${days.size} days. " +
        "Most on ${best.from.format(fullDate)}, ${best.count} ${words(best.count)}."
}
