package io.github.rohandroid14.gloss.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.SectionHeader
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun LibraryScreen(app: GlossApp, go: (String) -> Unit, contentPadding: PaddingValues) {
    val loaded by app.words.all.collectAsStateWithLifecycle<List<Word>?>(null)
    val words = loaded // null while loading, so the empty message never flashes
    val onOpen = { id: Long -> go(Routes.word(id)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            SectionHeader { BarButton(GlossIcons.Settings, "Settings", { go(Routes.SETTINGS) }) }
            Column(Modifier.padding(start = 26.dp, end = 26.dp, top = 20.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Library", Modifier.weight(1f), style = GlossType.Title)
                    if (words != null) {
                        Text(if (words.size == 1) "1 word" else "${words.size} words", style = GlossType.Small)
                    }
                }
            }
        }
        if (words == null) return@LazyColumn
        if (words.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().background(Gloss.colors.lilac).padding(26.dp)) {
                    Spacer(Modifier.height(70.dp))
                    Text("Met a new word?", style = GlossType.Title)
                    Spacer(Modifier.height(10.dp))
                    Text("Tap the round button below to add it.")
                }
            }
        }
        itemsIndexed(words, key = { _, word -> word.id }) { index, word ->
            if (index == 0) LatestWord(word) { onOpen(word.id) } else WordRow(word) { onOpen(word.id) }
        }
    }
}

@Composable
private fun LatestWord(word: Word, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Gloss.colors.lilac).clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 18.dp),
    ) {
        Text("Latest", style = GlossType.Label)
        Spacer(Modifier.height(34.dp))
        FittedWord(word.term, style = GlossType.Title)
        Text(word.meaning, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WordRow(word: Word, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(horizontal = 26.dp, vertical = 13.dp)) {
            Row {
                FittedWord(word.term, Modifier.weight(1f).alignByBaseline(), GlossType.Word)
                Text(
                    word.sourceTitle,
                    Modifier.padding(start = 12.dp).widthIn(max = 130.dp).alignByBaseline(),
                    style = GlossType.Small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(word.meaning, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        HorizontalDivider(thickness = 1.5.dp, color = Gloss.colors.ink)
    }
}
