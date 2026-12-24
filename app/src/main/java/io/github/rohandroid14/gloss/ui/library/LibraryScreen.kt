package io.github.rohandroid14.gloss.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.LibraryQuery
import io.github.rohandroid14.gloss.domain.LibrarySort
import io.github.rohandroid14.gloss.domain.isSameDay
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.components.BarButton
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
    val onOpen = { word: Word -> go(Routes.word(word.id)) }
    val stopFinding = {
        finding = false
        model.search(LibraryQuery(sort = query.sort))
    }
    BackHandler(enabled = finding, onBack = stopFinding)
    LaunchedEffect(state?.query) { if (finding) list.scrollToItem(0) }

    Column(Modifier.fillMaxSize().imePadding()) {
        // Not part of the list, which scrolls to the top after each letter; the next key press would get lost.
        if (finding) {
            Box(Modifier.padding(top = contentPadding.calculateTopPadding())) {
                FindBar(query, state?.sources.orEmpty(), model::search, stopFinding)
            }
        }
        val listPadding = if (finding) PaddingValues(bottom = contentPadding.calculateBottomPadding()) else contentPadding
        LazyColumn(Modifier.fillMaxSize(), list, listPadding) {
            val library = state
            item(key = "top") {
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
            when {
                library.total == 0 -> item(key = "empty") { Empty() }
                library.shown.isEmpty() -> item(key = "none") { NoResults { model.search(LibraryQuery(sort = query.sort)) } }
            }
            // The big block is about what was just read, so it only leads the plain, newest-first list.
            val latest = library.shown.firstOrNull()
                ?.takeIf { !finding && !library.query.narrows && library.query.sort == LibrarySort.NEWEST }
            if (latest != null) {
                item(key = "latest") {
                    LatestWord(latest, isSameDay(latest.addedAt, library.now), { onOpen(latest) }) { app.speaker.speak(latest.term) }
                }
            } else if (library.shown.isNotEmpty()) {
                item(key = "line") { Rule() }
            }
            items(if (latest != null) library.shown.drop(1) else library.shown, key = Word::id, contentType = { "word" }) { word ->
                WordRow(word) { onOpen(word) }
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
        library.query.sort != LibrarySort.NEWEST -> "$words, ${library.query.sort.inText}"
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

@Composable
private fun WordRow(word: Word, onClick: () -> Unit) {
    val source = word.sourceTitle.ifEmpty { word.sourceType.label.takeIf { word.sourceType != SourceType.BOOK }.orEmpty() }
    Column(Modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(horizontal = 26.dp, vertical = 13.dp)) {
            // Side by side, very large text would squeeze the word.
            val stacked = LocalDensity.current.fontScale > 1.3f
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FittedWord(word.term, Modifier.weight(1f).alignByBaseline(), GlossType.Word)
                if (!stacked) SourceText(source, Modifier.widthIn(max = 130.dp).alignByBaseline())
            }
            Text(word.shownMeaning, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (stacked && source.isNotEmpty()) SourceText(source)
        }
        Rule()
    }
}

@Composable
private fun SourceText(source: String, modifier: Modifier = Modifier) =
    Text(source, modifier, style = GlossType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)

private val Word.shownMeaning: String get() = meaning.ifEmpty { "No meaning yet" }
