package io.github.rohandroid14.gloss.ui.flashcards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.LearningState
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

/** Leafs through saved words. Nothing here changes when a word is due. */
@Composable
fun BrowseScreen(app: GlossApp, go: (String) -> Unit, onClose: () -> Unit) {
    val loaded by app.words.all.collectAsStateWithLifecycle<List<Word>?>(null)
    var filter by rememberSaveable { mutableStateOf<LearningState?>(null) }
    val all = loaded
    SessionScreen {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 14.dp, end = 26.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(GlossIcons.Back, "Back", onClose)
            Text("Browse", Modifier.padding(start = 6.dp).weight(1f), style = GlossType.Word)
        }
        Filters(filter) { filter = it }
        if (all == null) return@SessionScreen
        val words = remember(all, filter) { all.filter { filter == null || it.state == filter } }
        if (words.isEmpty()) {
            MessageBlock(Gloss.colors.lilac, emptyHeading(filter), emptyText(filter))
            return@SessionScreen
        }
        // Each filter starts at its own first card.
        key(filter) {
            val pager = rememberPagerState { words.size }
            HorizontalPager(pager, Modifier.weight(1f), key = { words[it].id }) { page ->
                words.getOrNull(page)?.let { word ->
                    Card(word, "${page + 1} of ${words.size}", app) { go(Routes.word(word.id)) }
                }
            }
        }
    }
}

@Composable
private fun Card(word: Word, position: String, app: GlossApp, onOpen: () -> Unit) {
    var flipped by rememberSaveable { mutableStateOf(false) }
    val flip = { flipped = !flipped }
    val label = if (flipped) "Show word" else "Show meaning"
    Column {
        Text(
            position,
            Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, bottom = 10.dp),
            style = GlossType.Small,
        )
        FlipCard(word, flipped, flip, { app.speaker.speak(word.term) }, Modifier.weight(1f))
        if (LocalDensity.current.fontScale > 1.3f) {
            SessionBar("Open card", onOpen, color = Gloss.colors.background, textColor = Gloss.colors.ink)
            SessionBar(label, flip)
        } else {
            Row {
                SessionBar(
                    "Open card",
                    onOpen,
                    Modifier.weight(1f),
                    color = Gloss.colors.background,
                    textColor = Gloss.colors.ink,
                )
                SessionBar(label, flip, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Filters(selected: LearningState?, onSelect: (LearningState?) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(horizontal = 22.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        (listOf(null) + LearningState.entries).forEach { state ->
            val chosen = state == selected
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(state) }
                    .padding(4.dp)
                    .then(if (chosen) Modifier.background(Gloss.colors.ink, CircleShape) else Modifier)
                    .border(1.5.dp, Gloss.colors.ink, CircleShape)
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    state?.label ?: "All",
                    color = if (chosen) Gloss.colors.onInk else Gloss.colors.ink,
                    style = GlossType.Small,
                )
            }
        }
        Spacer(Modifier)
    }
}

private fun emptyHeading(filter: LearningState?) =
    if (filter == null) "No words yet" else "No ${filter.label.lowercase()} words"

private fun emptyText(filter: LearningState?) = when (filter) {
    null -> "Words you add show up here."
    LearningState.NEW -> "Every word has been reviewed at least once."
    LearningState.LEARNING -> "Words move here after their first review."
    LearningState.MEMORIZED -> "Words move here once their next review is at least 3 weeks away."
}
