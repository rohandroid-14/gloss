package io.github.rohandroid14.gloss.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun AddScreen(app: GlossApp, onClose: () -> Unit, onOpen: (Long) -> Unit) {
    val model = viewModel { AddViewModel(app.dictionary, app.words) }
    val state by model.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(state.saved) { if (state.saved) onClose() }

    fun choose(match: Match) {
        focusManager.clearFocus()
        model.choose(match)
    }

    Column(Modifier.fillMaxSize().background(Gloss.colors.green).safeDrawingPadding().imePadding()) {
        BarButton(GlossIcons.Close, "Close", onClose, Modifier.padding(start = 14.dp, top = 4.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 26.dp)) {
            Spacer(Modifier.height(28.dp))
            Text("Which word did you meet?")
            Field(
                value = state.query,
                onChange = model::type,
                hint = "Type it here",
                label = "Word",
                style = GlossType.Title.copy(fontSize = 56.sp, lineHeight = 64.sp),
                modifier = Modifier.focusRequester(focus),
                capitalization = KeyboardCapitalization.None,
                onDone = { state.matches.firstOrNull()?.let(::choose) },
            )
            HorizontalDivider(thickness = 1.5.dp, color = Gloss.colors.ink)
            val chosen = state.chosen
            when {
                chosen != null -> Details(chosen, state, model)
                state.matches.isNotEmpty() -> state.matches.forEach { match -> MatchRow(match) { choose(match) } }
                state.searched -> Text(
                    "That word isn’t in the dictionary. Check the spelling.",
                    Modifier.padding(top = 18.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
        }
        state.chosen?.let { chosen ->
            val existing = state.existingId
            Button(
                onClick = { if (existing != null) onOpen(existing) else model.save() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp).heightIn(min = 64.dp),
            ) {
                Text(
                    if (existing != null) "Open ${chosen.word}" else "Save ${chosen.word}",
                    style = GlossType.Body.copy(fontSize = 18.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MatchRow(match: Match, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.padding(vertical = 14.dp)) {
            Text(match.word, Modifier.alignByBaseline(), style = GlossType.Word)
            Text(
                match.entries.first().senses.first().gloss,
                Modifier.weight(1f).padding(start = 16.dp).alignByBaseline(),
                style = GlossType.Small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
        HorizontalDivider(thickness = 1.5.dp, color = Gloss.colors.ink)
    }
}

@Composable
private fun ColumnScope.Details(chosen: Match, state: AddState, model: AddViewModel) {
    val entry = chosen.entries.first()
    Text(entry.partOfSpeech, Modifier.padding(top = 16.dp), style = GlossType.Small)
    Text(entry.senses.first().gloss, Modifier.padding(top = 4.dp, bottom = 22.dp), style = GlossType.Large)
    if (state.existingId != null) {
        Text("This word is already in your library.", style = GlossType.Body)
        return
    }
    Text("Where did you meet it?", style = GlossType.Label)
    Field(state.source, model::source, "Book, article, video", "Source", GlossType.Large)
    HorizontalDivider(color = Gloss.colors.ink)
    Spacer(Modifier.height(18.dp))
    Text("What was happening?", style = GlossType.Label)
    Field(state.note, model::note, "A note to remember it by", "Note", GlossType.Large, singleLine = false)
    HorizontalDivider(color = Gloss.colors.ink)
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    label: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    onDone: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { contentDescription = label },
        textStyle = style.copy(color = Gloss.colors.ink),
        singleLine = singleLine,
        cursorBrush = SolidColor(Gloss.colors.ink),
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            imeAction = if (onDone != null) ImeAction.Search else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onSearch = { onDone?.invoke() }),
        decorationBox = { input ->
            Box {
                if (value.isEmpty()) Text(hint, style = style, color = Gloss.colors.ink.copy(alpha = 0.55f), maxLines = 1)
                input()
            }
        },
    )
}
