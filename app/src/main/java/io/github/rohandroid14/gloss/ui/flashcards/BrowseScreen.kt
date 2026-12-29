package io.github.rohandroid14.gloss.ui.flashcards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.rohandroid14.gloss.ui.theme.PastelColors
import io.github.rohandroid14.gloss.ui.theme.PastelSurface
import io.github.rohandroid14.gloss.ui.theme.asPastel
import io.github.rohandroid14.gloss.ui.theme.browseCardColor
import kotlin.random.Random

private enum class BrowseFilter(val label: String) {
    ALL_RECENT("All - Recent"),
    ALL_SHUFFLE("All - Shuffle"),
    NEW("New"),
    LEARNING("Learning"),
    MEMORIZED("Memorized"),
}

/** Leafs through saved words. Nothing here changes when a word is due. */
@Composable
fun BrowseScreen(app: GlossApp, go: (String) -> Unit, onClose: () -> Unit) {
    val loaded by app.words.all.collectAsStateWithLifecycle<List<Word>?>(null)
    var filter by rememberSaveable { mutableStateOf(BrowseFilter.ALL_RECENT) }
    var shuffleSeed by rememberSaveable { mutableIntStateOf(1) }
    var flippedWordId by rememberSaveable { mutableStateOf<Long?>(null) }
    val all = loaded
    SessionScreen {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 14.dp, end = 26.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(GlossIcons.Back, "Back", onClose)
            Text("Browse", Modifier.padding(start = 6.dp).weight(1f), style = GlossType.Word)
        }
        Filters(filter) { selected ->
            if (selected == BrowseFilter.ALL_SHUFFLE) shuffleSeed++
            filter = selected
            flippedWordId = null
        }
        if (all == null) return@SessionScreen
        val words = remember(all, filter, shuffleSeed) {
            when (filter) {
                BrowseFilter.ALL_RECENT -> all
                BrowseFilter.ALL_SHUFFLE -> all.shuffled(Random(shuffleSeed))
                BrowseFilter.NEW -> all.filter { it.state == LearningState.NEW }
                BrowseFilter.LEARNING -> all.filter { it.state == LearningState.LEARNING }
                BrowseFilter.MEMORIZED -> all.filter { it.state == LearningState.MEMORIZED }
            }
        }
        if (words.isEmpty()) {
            PastelSurface(PastelColors.Lilac, Modifier.fillMaxWidth()) {
                MessageBlock(PastelColors.Lilac, emptyHeading(filter), emptyText(filter))
            }
            return@SessionScreen
        }
        // Each filter and shuffle starts at its own first card.
        key(filter, shuffleSeed) {
            val pager = rememberPagerState { words.size }
            val currentIndex = pager.currentPage.coerceIn(0, words.lastIndex)
            val currentWord = words[currentIndex]
            val flipped = flippedWordId == currentWord.id
            val flip = { flippedWordId = if (flipped) null else currentWord.id }
            val label = if (flipped) "Show word" else "Show meaning"
            Text(
                "${currentIndex + 1} of ${words.size}",
                Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, bottom = 10.dp),
                style = GlossType.Small,
            )
            VerticalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                flingBehavior = PagerDefaults.flingBehavior(state = pager, snapPositionalThreshold = 0.14f),
                key = { words[it].id },
            ) { page ->
                words.getOrNull(page)?.let { word ->
                    val cardFlipped = flippedWordId == word.id
                    FlipCard(
                        word = word,
                        flipped = cardFlipped,
                        onFlip = { flippedWordId = if (cardFlipped) null else word.id },
                        onSpeak = { app.speaker.speak(word.term) },
                        modifier = Modifier.fillMaxSize(),
                        cardColor = browseCardColor(page).asPastel(),
                        usePastelSurface = true,
                        canFlipBack = true,
                    )
                }
            }
            val openCard = { go(Routes.word(currentWord.id)) }
            if (LocalDensity.current.fontScale > 1.3f) {
                SessionBar("Open card", openCard, color = Gloss.colors.background, textColor = Gloss.colors.ink)
                SessionBar(label, flip)
            } else {
                Row {
                    SessionBar(
                        "Open card",
                        openCard,
                        Modifier.weight(1f),
                        color = Gloss.colors.background,
                        textColor = Gloss.colors.ink,
                    )
                    SessionBar(label, flip, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Filters(selected: BrowseFilter, onSelect: (BrowseFilter) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(horizontal = 22.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BrowseFilter.entries.forEach { option ->
            val chosen = option == selected
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(option) }
                    .padding(4.dp)
                    .then(if (chosen) Modifier.background(Gloss.colors.ink, CircleShape) else Modifier)
                    .border(1.5.dp, Gloss.colors.ink, CircleShape)
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.label,
                    color = if (chosen) Gloss.colors.onInk else Gloss.colors.ink,
                    style = GlossType.Small,
                )
            }
        }
        Spacer(Modifier)
    }
}

private fun emptyHeading(filter: BrowseFilter) = when (filter) {
    BrowseFilter.ALL_RECENT, BrowseFilter.ALL_SHUFFLE -> "No words yet"
    BrowseFilter.NEW -> "No new words"
    BrowseFilter.LEARNING -> "No learning words"
    BrowseFilter.MEMORIZED -> "No memorized words"
}

private fun emptyText(filter: BrowseFilter) = when (filter) {
    BrowseFilter.ALL_RECENT, BrowseFilter.ALL_SHUFFLE -> "Words you add show up here."
    BrowseFilter.NEW -> "Every word has been reviewed at least once."
    BrowseFilter.LEARNING -> "Words move here after their first review."
    BrowseFilter.MEMORIZED -> "Words move here once their next review is at least 3 weeks away."
}
