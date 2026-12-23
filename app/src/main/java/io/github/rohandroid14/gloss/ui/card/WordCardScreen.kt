package io.github.rohandroid14.gloss.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun WordCardScreen(app: GlossApp, id: Long, go: (String) -> Unit, onBack: () -> Unit) {
    val word = remember(id) { app.words.observe(id) }.collectAsStateWithLifecycle(null).value ?: return
    Column(Modifier.fillMaxSize().background(Gloss.colors.background).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(Gloss.colors.lilac).statusBarsPadding()) {
            BarButton(GlossIcons.Back, "Back", onBack, Modifier.padding(start = 14.dp, top = 4.dp))
            Column(Modifier.padding(start = 26.dp, end = 26.dp, top = 56.dp, bottom = 24.dp)) {
                FittedWord(word.term)
                Spacer(Modifier.height(10.dp))
                val first = word.entries.firstOrNull()
                Text(listOfNotNull(first?.partOfSpeech, first?.ipa?.firstOrNull()).joinToString("   "))
            }
        }
        word.entries.forEachIndexed { index, entry -> Entry(entry, showPartOfSpeech = index > 0) }
        if (word.sourceTitle.isNotEmpty() || word.note.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(Gloss.colors.pink).padding(26.dp)) {
                Row {
                    Text("Where I met it", Modifier.weight(1f), style = GlossType.Label)
                    Text(word.sourceTitle, Modifier.padding(start = 12.dp), style = GlossType.Small)
                }
                if (word.note.isNotEmpty()) {
                    Text(word.note, Modifier.padding(top = 10.dp), style = GlossType.Word)
                }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun Entry(entry: DictionaryEntry, showPartOfSpeech: Boolean) {
    Column(Modifier.padding(horizontal = 26.dp)) {
        if (showPartOfSpeech) Text(entry.partOfSpeech, Modifier.padding(top = 18.dp), style = GlossType.Label)
        entry.senses.forEach { sense ->
            Text(sense.gloss, Modifier.padding(top = 16.dp), style = GlossType.Large)
            sense.examples.forEach { Text("“$it”", Modifier.padding(top = 6.dp), color = Gloss.colors.muted) }
        }
        Spacer(Modifier.height(16.dp))
        if (entry.etymology.isNotEmpty()) {
            HorizontalDivider(thickness = 1.5.dp, color = Gloss.colors.ink)
            Text("Origin", Modifier.padding(top = 16.dp), style = GlossType.Label)
            Text(entry.etymology, Modifier.padding(top = 4.dp, bottom = 16.dp))
        }
        HorizontalDivider(thickness = 1.5.dp, color = Gloss.colors.ink)
    }
}
