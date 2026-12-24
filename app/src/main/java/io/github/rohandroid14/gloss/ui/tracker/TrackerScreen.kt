package io.github.rohandroid14.gloss.ui.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.domain.SourceCount
import io.github.rohandroid14.gloss.domain.Span
import io.github.rohandroid14.gloss.domain.Stats
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.components.Pill
import io.github.rohandroid14.gloss.ui.components.PrimaryButton
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.components.SectionHeader
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun TrackerScreen(app: GlossApp, go: (String) -> Unit, contentPadding: PaddingValues) {
    val stats by viewModel { TrackerViewModel(app.words) }.stats.collectAsStateWithLifecycle()
    Tracker(stats, { go(Routes.ADD) }, contentPadding)
}

/** [stats] is null while loading. */
@Composable
internal fun Tracker(stats: Stats?, onAdd: () -> Unit, contentPadding: PaddingValues) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()) // Outside the scrolling part, so nothing runs under the clock.
            .verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding()),
    ) {
        SectionHeader { if (stats != null && stats.streak > 0) Pill("${stats.streak} day streak") }
        Text(
            "Your reading,\nin words",
            Modifier.padding(horizontal = 26.dp, vertical = 18.dp).semantics { heading() },
            style = GlossType.Title,
        )
        when {
            stats == null -> Unit
            stats.total == 0 -> Empty(onAdd)
            else -> {
                AddedBlock(stats)
                ProgressBlock(stats)
                HeatmapBlock(stats)
                SourcesBlock(stats)
            }
        }
    }
}

@Composable
private fun Empty(onAdd: () -> Unit) = Block(Gloss.colors.lilac) {
    Spacer(Modifier.height(60.dp))
    Text("Nothing to count yet", style = GlossType.Heading)
    Spacer(Modifier.height(10.dp))
    Text("Add a word when you meet one while reading. This page then shows how often that happens.")
    Spacer(Modifier.height(22.dp))
    PrimaryButton("Add a word", onAdd, Modifier.fillMaxWidth())
}

@Composable
private fun AddedBlock(stats: Stats) = Block(Gloss.colors.pink) {
    var span by rememberSaveable { mutableStateOf(Span.DAYS) }
    val added = stats.added.getValue(span)
    val total = added.sumOf { it.count }
    Figure(
        total,
        "${words(total)} added " + when (span) {
            Span.DAYS -> "this week"
            Span.WEEKS -> "in the last ${added.size} weeks"
            Span.MONTHS -> "in the last ${added.size} months"
        },
    )
    AddedChart(added, span, stats.today)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Span.entries.forEach { option ->
            val selected = option == span
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(if (selected) Gloss.colors.ink else Color.Transparent)
                    .selectable(selected, role = Role.RadioButton) { span = option }
                    .padding(horizontal = 6.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.label,
                    color = if (selected) Gloss.colors.onInk else Gloss.colors.ink,
                    style = GlossType.Small,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun ProgressBlock(stats: Stats) = Block(Gloss.colors.lilac) {
    Figure(stats.memorized, "memorized, ${stats.learning}\u00A0learning, ${stats.new}\u00A0new")
    if (stats.reviewsThisWeek > 0) {
        Text(
            "${stats.reviewsThisWeek} ${if (stats.reviewsThisWeek == 1) "review" else "reviews"} this week",
            Modifier.padding(top = 4.dp),
            style = GlossType.Small,
        )
    }
}

@Composable
private fun HeatmapBlock(stats: Stats) = Block(Gloss.colors.green) { Heatmap(stats.heatmap, stats.today) }

@Composable
private fun SourcesBlock(stats: Stats) = Block(Gloss.colors.background) {
    Text("Where your words come from", Modifier.semantics { heading() }, style = GlossType.Label)
    Spacer(Modifier.height(4.dp))
    stats.topSources.forEach { SourceRow(it) }
    Text(typesSentence(stats.types), Modifier.padding(top = 12.dp))
}

@Composable
private fun SourceRow(source: SourceCount) {
    Row(Modifier.semantics(mergeDescendants = true) {}.padding(vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(source.title, style = GlossType.Word, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(source.type.label, style = GlossType.Small)
        }
        Text("${source.count} ${words(source.count)}", Modifier.padding(start = 16.dp, top = 11.dp), style = GlossType.Small)
    }
    Rule()
}

/** The tracker's large number with its explanation, read out as one sentence. */
@Composable
private fun Figure(number: Int, caption: String) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    Text("$number", style = GlossType.Title)
    Text(caption)
}

/** A full-width block of colour. */
@Composable
private fun Block(color: Color, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().background(color).padding(horizontal = 26.dp, vertical = 18.dp), content = content)

internal fun words(count: Int) = if (count == 1) "word" else "words"

/** For example "12 from books, 3 from articles, 1 without a source". A number stays on one line with its next word. */
internal fun typesSentence(types: List<Pair<SourceType?, Int>>): String = types.joinToString(", ") { (type, count) ->
    val one = count == 1
    when (type) {
        null -> "$count\u00A0without a source"
        SourceType.BOOK -> "$count\u00A0from ${if (one) "a book" else "books"}"
        SourceType.ARTICLE -> "$count\u00A0from ${if (one) "an article" else "articles"}"
        SourceType.VIDEO -> "$count\u00A0from ${if (one) "a video" else "videos"}"
        SourceType.PODCAST -> "$count\u00A0from ${if (one) "a podcast" else "podcasts"}"
        SourceType.OTHER -> "$count\u00A0from elsewhere"
    }
}
