package io.github.rohandroid14.gloss.ui.add

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.edit.Heading
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

/** Dictionary words close to what was said or typed, and what to do when there are none. */
@Composable
fun Matches(state: AddState, onChoose: (Match) -> Unit, onLookUp: () -> Unit, onReconsider: () -> Unit) {
    if (state.settled) {
        if (state.matches.size > 1) LinkButton("Other matches", onReconsider)
        return
    }
    val term = state.query.trim()
    val known = state.chosen?.entries?.isNotEmpty() == true
    val missing = state.searched && !known
    // While typing, longer words are likelier than a lookup online, so they come first.
    val offerLast = state.online == OnlineSearch.NOT_ASKED && state.matches.isNotEmpty()
    if (missing && !offerLast) {
        Status(state.online, term, noMatches = state.matches.isEmpty(), onLookUp)
        if (state.matches.isNotEmpty() && state.online != OnlineSearch.NOT_ASKED) {
            Heading("Did you mean", Modifier.padding(top = 20.dp, bottom = 6.dp))
        }
    }
    state.matches.forEach { match -> MatchRow(match, match.word == state.chosen?.word) { onChoose(match) } }
    if (missing && offerLast) Status(state.online, term, noMatches = false, onLookUp)
}

@Composable
private fun Status(online: OnlineSearch, term: String, noMatches: Boolean, onLookUp: () -> Unit) {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (online) {
        OnlineSearch.NOT_ASKED -> {
            if (noMatches) Text("“$term” isn’t in the dictionary. Check the spelling, or look online.", live.padding(top = 18.dp))
            LinkButton("Look up “$term” online", onLookUp)
        }
        OnlineSearch.LOOKING -> Row(live.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), color = Gloss.colors.ink, strokeWidth = 1.5.dp)
            Text("Looking for “$term” online", Modifier.padding(start = 14.dp))
        }
        OnlineSearch.NOT_FOUND -> Text(
            "No meaning found for “$term”, here or online. Check the spelling, or save it without a meaning.",
            live.padding(top = 18.dp),
        )
        OnlineSearch.UNAVAILABLE -> Text(
            "“$term” isn’t in the offline dictionary, and Gloss couldn’t look online. " +
                "Save it without a meaning, and Gloss will look for it when you’re online.",
            live.padding(top = 18.dp),
        )
    }
}

@Composable
private fun MatchRow(match: Match, chosen: Boolean, onClick: () -> Unit) {
    val gloss = match.entries.firstOrNull()?.senses?.firstOrNull()?.gloss.orEmpty()
    Column(Modifier.selectable(chosen, role = Role.Button, onClick = onClick)) {
        // Side by side, very large text would leave no room for the meaning.
        if (LocalDensity.current.fontScale > 1.3f) {
            Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FittedWord(match.word, Modifier.weight(1f), GlossType.Word)
                    if (chosen) Icon(GlossIcons.Check, null, Modifier.size(22.dp))
                }
                Text(gloss, style = GlossType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(match.word, Modifier.widthIn(max = 220.dp), style = GlossType.Word, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (chosen) Icon(GlossIcons.Check, null, Modifier.padding(start = 10.dp).size(18.dp))
                Text(
                    gloss,
                    Modifier.weight(1f).padding(start = 16.dp),
                    style = GlossType.Small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
            }
        }
        Rule()
    }
}
