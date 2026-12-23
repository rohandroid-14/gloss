package io.github.rohandroid14.gloss.ui.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.ui.add.MatchRow
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.components.Rule

/** Corrects a word that was saved without a meaning. */
@Composable
fun SpellingFields(
    word: Word,
    state: EditState,
    hearing: Hearing,
    openSettings: (() -> Unit)?,
    onSpeak: () -> Unit,
    onType: (String) -> Unit,
    onChoose: (Match) -> Unit,
    onMeaning: (Int, Int) -> Unit,
    onKeep: () -> Unit,
) {
    val correction = state.correction
    Heading("Spelling")
    SpokenField(
        value = correction?.text ?: word.term,
        onChange = onType,
        label = "Spelling",
        hint = "Type the word",
        hearing = hearing,
        onMic = onSpeak,
        openSettings = openSettings,
        singleLine = true,
        capitalization = KeyboardCapitalization.None,
    )
    Text(explanation(word, state), Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
    if (!word.definitionPending) LinkButton("Keep ${word.term}", onKeep)
    if (correction == null) return

    if (correction.matches.isNotEmpty()) {
        Column(Modifier.padding(top = 14.dp)) {
            if (correction.chosen == null) Heading("Did you mean", Modifier.padding(bottom = 6.dp)) else Rule()
            correction.matches.forEach { match -> MatchRow(match, match.word == correction.chosen?.word) { onChoose(match) } }
        }
    }
    val chosen = correction.chosen
    if (chosen != null && correction.takenBy == null) {
        MeaningPicker(
            chosen.word, chosen.entries, correction.meaning.entry, correction.meaning.sense, onMeaning, Modifier.padding(top = 24.dp),
        )
    }
}

private fun explanation(word: Word, state: EditState): String {
    val correction = state.correction
    return when {
        correction?.takenBy != null -> "“${correction.term}” is already in your library, so this word can’t have the same spelling."
        !word.definitionPending ->
            "Gloss just found a meaning for “${word.term}”: ${word.meaning} Save your new spelling to replace it, or keep this one."
        !state.canSave -> "A word needs a spelling."
        correction == null || !state.respelled ->
            "This word has no meaning yet. Correct the spelling, or leave it and Gloss will look for it when you’re online."
        correction.unreadable ->
            "The dictionary can’t be read right now. You can save this spelling, and Gloss will look for its meaning later."
        correction.chosen != null -> "Found in the dictionary."
        correction.searched ->
            "“${correction.term}” isn’t in the offline dictionary. You can save it, and Gloss will look for its meaning when you’re online."
        else -> "Looking it up"
    }
}
