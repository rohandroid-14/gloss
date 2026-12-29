package io.github.rohandroid14.gloss.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.LibraryQuery
import io.github.rohandroid14.gloss.domain.LibrarySort
import io.github.rohandroid14.gloss.domain.groupLetter
import io.github.rohandroid14.gloss.domain.isSameDay
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.Choice
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.components.Pill
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.components.SectionHeader
import io.github.rohandroid14.gloss.ui.components.StatusBarCover
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun LibraryScreen(app: GlossApp, go: (String) -> Unit, contentPadding: PaddingValues) {
    val model = viewModel { LibraryViewModel(app.words, createSavedStateHandle()) }
    val state by model.state.collectAsStateWithLifecycle()
    val query by model.query.collectAsStateWithLifecycle()
    var finding by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val onOpen = remember(go) { { word: Word -> go(Routes.word(word.id)) } }
    val selectNewest = remember(model) { { model.search { copy(sort = LibrarySort.NEWEST) } } }
    val selectAlphabetical = remember(model) { { model.search { copy(sort = LibrarySort.A_TO_Z) } } }
    val stopFinding = {
        finding = false
        model.search(LibraryQuery(sort = query.sort))
    }
    BackHandler(enabled = finding, onBack = stopFinding)
    LaunchedEffect(state?.query) { if (finding) list.scrollToItem(0) }

    val library = state
    // The big block is about what was just read, so it only leads the plain, newest-first list.
    val latest = library?.shown?.firstOrNull()
        ?.takeIf { !finding && !library.query.narrows && library.query.sort == LibrarySort.NEWEST }
    val alphabetical = library?.query?.sort == LibrarySort.A_TO_Z && library.query.text.isBlank()
    val rows = remember(library?.shown, latest) {
        val shown = library?.shown.orEmpty()
        if (latest != null) shown.drop(1) else shown
    }
    val alphabeticalMarks = remember(rows, alphabetical) {
        if (!alphabetical || rows.isEmpty()) null
        else {
            val badges = CharArray(rows.size)
            val rules = BooleanArray(rows.size)
            var prev = groupLetter(rows[0].term)
            badges[0] = prev
            for (i in 1 until rows.size) {
                val next = groupLetter(rows[i].term)
                if (next != prev) {
                    badges[i] = next
                    rules[i - 1] = true
                    prev = next
                }
            }
            AlphabeticalMarks(badges, rules)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        // Not part of the list, which scrolls to the top after each letter; the next key press would get lost.
        if (finding) {
            Box(Modifier.padding(top = contentPadding.calculateTopPadding())) {
                FindBar(query, library?.sources.orEmpty(), model::search, stopFinding)
            }
        }
        val listPadding = if (finding) PaddingValues(bottom = contentPadding.calculateBottomPadding()) else contentPadding
        LazyColumn(Modifier.fillMaxSize(), list, listPadding) {
            item(key = "top", contentType = "top") {
                if (!finding) {
                    SectionHeader {
                        if (library != null && library.total > 0) BarButton(GlossIcons.Search, "Search and sort", { finding = true })
                        BarButton(GlossIcons.Settings, "Settings", { go(Routes.SETTINGS) })
                        if (library != null && library.due > 0) {
                            Pill("${library.due} due", Modifier.padding(start = 6.dp)) { go(Routes.REVIEW) }
                        }
                    }
                }
                if (library != null) Title(library, finding)
            }
            if (library == null) return@LazyColumn
            if (!finding && library.total > 0) {
                item(key = "sort", contentType = "sort") {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, bottom = 14.dp).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Choice(LibrarySort.NEWEST.label, library.query.sort == LibrarySort.NEWEST, selectNewest)
                        Choice(LibrarySort.A_TO_Z.label, library.query.sort == LibrarySort.A_TO_Z, selectAlphabetical)
                    }
                }
            }
            when {
                library.total == 0 -> item(key = "empty", contentType = "empty") { Empty() }
                library.shown.isEmpty() -> item(key = "none", contentType = "none") { NoResults { model.search(LibraryQuery(sort = query.sort)) } }
            }
            if (latest != null) {
                item(key = "latest", contentType = "latest") {
                    LatestWord(latest, isSameDay(latest.addedAt, library.now), { onOpen(latest) }) { app.speaker.speak(latest.term) }
                }
            } else if (library.shown.isNotEmpty()) {
                item(key = "line", contentType = "line") { Rule() }
            }
            itemsIndexed(
                rows,
                key = { _, word -> word.id },
                contentType = { index, _ ->
                    if (alphabeticalMarks != null && alphabeticalMarks.letterBadges[index] != '\u0000') "word_headed" else "word"
                },
            ) { index, word ->
                val badge = alphabeticalMarks?.letterBadges?.get(index)?.takeIf { it != '\u0000' }
                val showRule = alphabeticalMarks?.showRules?.get(index) ?: true
                if (badge != null) {
                    Column {
                        LetterBadge(badge)
                        WordRow(word, showRule = showRule, showSource = !alphabetical) { onOpen(word) }
                    }
                } else {
                    WordRow(word, showRule = showRule, showSource = !alphabetical) { onOpen(word) }
                }
            }
        }
    }
    StatusBarCover(Gloss.colors.background)
}

@Composable
private fun Title(library: LibraryState, finding: Boolean) {
    val words = if (library.total == 1) "1 word" else "${library.total} words"
    val count = when {
        library.query.narrows -> "${library.shown.size} of $words"
        library.query.sort == LibrarySort.DUE_SOONEST -> "$words, ${library.query.sort.inText}"
        finding && library.query.sort != LibrarySort.NEWEST -> "$words, ${library.query.sort.inText}"
        else -> words
    }
    if (finding) {
        Text(count, Modifier.padding(horizontal = 26.dp, vertical = 14.dp), style = GlossType.Small)
        return
    }
    Row(Modifier.padding(start = 26.dp, end = 26.dp, top = 20.dp, bottom = 18.dp)) {
        Text("Library", Modifier.weight(1f).alignByBaseline(), style = GlossType.Title)
        Text(count, Modifier.widthIn(max = 150.dp).alignByBaseline(), style = GlossType.Small)
    }
}

@Composable
private fun Empty() {
    Column(Modifier.fillMaxWidth().background(Gloss.colors.lilac).padding(26.dp)) {
        Spacer(Modifier.height(70.dp))
        Text("Met a new word?", style = GlossType.Title)
        Spacer(Modifier.height(10.dp))
        Text("Tap the round button below and say it.")
    }
}

@Composable
private fun NoResults(onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Gloss.colors.lilac).padding(26.dp)) {
        Text("No words fit", style = GlossType.Heading)
        Text("Try a shorter search, or fewer filters.", Modifier.padding(top = 8.dp))
        LinkButton("Clear search and filters", onClear)
    }
}

@Composable
private fun LatestWord(word: Word, addedToday: Boolean, onClick: () -> Unit, onSpeak: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Gloss.colors.lilac).clickable(onClick = onClick)
            .padding(start = 26.dp, end = 26.dp, top = 14.dp, bottom = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (addedToday) "Added today" else "Latest",
                Modifier.clip(CircleShape).background(Gloss.colors.surface.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 6.dp),
                style = GlossType.Small,
            )
            Spacer(Modifier.weight(1f))
            BarButton(GlossIcons.Sound, "Hear ${word.term}", onSpeak)
        }
        Spacer(Modifier.height(26.dp))
        FittedWord(word.term, style = GlossType.Title)
        Text(word.shownMeaning, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private class AlphabeticalMarks(val letterBadges: CharArray, val showRules: BooleanArray)

private val BadgeShape = RoundedCornerShape(8.dp)

@Composable
private fun LetterBadge(letter: Char) {
    Box(
        Modifier
            .padding(start = 26.dp, top = 14.dp, bottom = 2.dp)
            .sizeIn(minWidth = 28.dp, minHeight = 28.dp)
            .clip(BadgeShape)
            .background(Gloss.colors.lilac)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            letter.toString(),
            color = Gloss.colors.ink,
            style = GlossType.LetterMark,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun WordRow(word: Word, showRule: Boolean = true, showSource: Boolean = true, onClick: () -> Unit) {
    val source = if (showSource) word.sourceTitle.ifEmpty { word.sourceType.label } else ""
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(horizontal = 26.dp, vertical = 13.dp)) {
            // Side by side, very large text would squeeze the word.
            val stacked = LocalDensity.current.fontScale > 1.3f
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FittedWord(word.term, Modifier.weight(1f).alignByBaseline(), GlossType.Word)
                if (showSource && !stacked) SourceText(source, Modifier.widthIn(max = 130.dp).alignByBaseline())
            }
            Text(word.shownMeaning, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showSource && stacked && source.isNotEmpty()) SourceText(source)
        }
        if (showRule) Rule()
    }
}

@Composable
private fun SourceText(source: String, modifier: Modifier = Modifier) =
    Text(source, modifier, style = GlossType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)

private val Word.shownMeaning: String get() = meaning.ifEmpty { "No meaning yet" }
