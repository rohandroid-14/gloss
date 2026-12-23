package io.github.rohandroid14.gloss.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.domain.usageOf
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

/** One meaning with its place: entries[entry].senses[sense]. */
data class Meaning(val entry: Int, val sense: Int, val partOfSpeech: String, val text: Sense)

fun meaningsOf(entries: List<DictionaryEntry>): List<Meaning> = entries.flatMapIndexed { e, entry ->
    entry.senses.mapIndexed { s, sense -> Meaning(e, s, entry.partOfSpeech, sense) }
}

private const val SHORT_LIST = 4

/** Lets the reader tap the meaning they met. Long lists start short, but never hide the chosen one. */
@Composable
fun MeaningPicker(
    word: String,
    entries: List<DictionaryEntry>,
    entryIndex: Int,
    senseIndex: Int,
    onChoose: (entryIndex: Int, senseIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val all = meaningsOf(entries)
    if (all.isEmpty()) return
    var showAll by rememberSaveable(word) { mutableStateOf(false) }
    Column(modifier) {
        if (all.size == 1) {
            Heading(all.single().partOfSpeech.replaceFirstChar(Char::uppercase))
            Usage(all.single().text)
            Text(all.single().text.gloss, Modifier.padding(top = 4.dp), style = GlossType.Large)
            return@Column
        }
        Heading("Which meaning did you meet?")
        val isChosen = { it: Meaning -> it.entry == entryIndex && it.sense == senseIndex }
        // Hiding a single meaning would save nothing.
        val shown = if (showAll || all.size <= SHORT_LIST + 1) all else all.filterIndexed { i, m -> i < SHORT_LIST || isChosen(m) }
        Column(Modifier.selectableGroup()) {
            shown.forEachIndexed { index, meaning ->
                if (index == 0 || shown[index - 1].entry != meaning.entry) {
                    Text(meaning.partOfSpeech, Modifier.padding(top = 12.dp), style = GlossType.Small)
                }
                MeaningRow(meaning, isChosen(meaning)) { onChoose(meaning.entry, meaning.sense) }
            }
        }
        if (shown.size < all.size) LinkButton("Show all ${all.size} meanings", { showAll = true })
    }
}

@Composable
private fun MeaningRow(meaning: Meaning, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) Gloss.colors.ink else Gloss.colors.surface)
                .border(1.5.dp, Gloss.colors.ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(GlossIcons.Check, null, Modifier.size(14.dp), tint = Gloss.colors.onInk)
        }
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            Usage(meaning.text)
            Text(meaning.text.gloss)
        }
    }
}

@Composable
fun Usage(sense: Sense, modifier: Modifier = Modifier) {
    val usage = usageOf(sense.tags)
    if (usage.isNotEmpty()) Text(usage.replaceFirstChar(Char::uppercase), modifier, style = GlossType.Small)
}
