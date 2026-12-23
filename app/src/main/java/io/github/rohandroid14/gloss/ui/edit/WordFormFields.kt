package io.github.rohandroid14.gloss.ui.edit

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.speech.Dictation
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.Choice
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.components.Suggestion
import io.github.rohandroid14.gloss.ui.theme.GlossType

/** Voice for the fields of a form. [openSettings] is set when only the settings page can turn the microphone on. */
class FormVoice(
    private val target: FormField?,
    private val hearing: Hearing,
    val openSettings: (() -> Unit)?,
    private val listen: (FormField) -> Unit,
    private val finish: () -> Unit,
) {
    fun hearing(field: FormField): Hearing = if (field == target) hearing else Hearing.Off

    fun tap(field: FormField) = if (hearing(field).active) finish() else listen(field)
}

/** Where the word was met, a note and own sentences. Everything is optional. */
@Composable
fun WordFormFields(
    form: WordForm,
    sources: List<Source>,
    voice: FormVoice,
    onForm: (WordForm.() -> WordForm) -> Unit,
    onRemoveExample: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Heading("Where did you meet it?")
        FormInput(form, FormField.SourceTitle, "Source", "Title, if you like", voice, onForm, singleLine = true)
        val typed = form.sourceTitle.trim()
        val offered = sources.filter { it.title.contains(typed, ignoreCase = true) && it.title != typed }
        if (offered.isNotEmpty()) {
            Text("Last used", Modifier.padding(top = 12.dp, bottom = 6.dp), style = GlossType.Small)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                offered.forEach { source ->
                    Suggestion(source.title, { onForm { withSource(source) } }, Modifier.widthIn(max = 240.dp))
                }
            }
        }
        FlowRow(
            Modifier.padding(top = 14.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SourceType.entries.forEach { type ->
                Choice(type.label, form.sourceType == type, { onForm { copy(sourceType = type) } })
            }
        }
        Spacer(Modifier.height(26.dp))
        Heading("What was happening?")
        FormInput(form, FormField.Note, "Note", "A note to remember it by", voice, onForm)
        Spacer(Modifier.height(26.dp))
        Heading("Your own sentences")
        // Typing goes on in a sentence that was just added, not in the field above it.
        var added by remember { mutableStateOf<Int?>(null) }
        form.examples.indices.forEach { index ->
            val focus = remember { FocusRequester() }
            LaunchedEffect(added) {
                if (added == index) {
                    focus.requestFocus()
                    added = null
                }
            }
            FormInput(
                form, FormField.Example(index), "Sentence ${index + 1}", "Use the word in a sentence", voice, onForm,
                focus = focus,
            ) {
                BarButton(GlossIcons.Close, "Remove sentence ${index + 1}", { onRemoveExample(index) })
            }
        }
        LinkButton(if (form.examples.isEmpty()) "Add a sentence" else "Add another sentence", {
            added = form.examples.size
            onForm { withExample() }
        })
    }
}

@Composable
private fun FormInput(
    form: WordForm,
    field: FormField,
    label: String,
    hint: String,
    voice: FormVoice,
    onForm: (WordForm.() -> WordForm) -> Unit,
    singleLine: Boolean = false,
    focus: FocusRequester? = null,
    end: @Composable () -> Unit = {},
) = SpokenField(
    value = form[field],
    onChange = { onForm { with(field, it) } },
    label = label,
    hint = hint,
    hearing = voice.hearing(field),
    onMic = { voice.tap(field) },
    openSettings = voice.openSettings,
    singleLine = singleLine,
    fieldModifier = if (focus != null) Modifier.focusRequester(focus) else Modifier,
    end = { end() },
)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = GlossType.Label)

@Composable
fun DiscardDialog(title: String, text: String, onKeep: () -> Unit, onDiscard: () -> Unit) = AlertDialog(
    onDismissRequest = onKeep,
    title = { Text(title, style = GlossType.Word) },
    text = { Text(text) },
    confirmButton = { TextButton(onKeep) { Text("Keep editing") } },
    dismissButton = { TextButton(onDiscard) { Text("Discard") } },
)

@Composable
fun SaveFailed(modifier: Modifier = Modifier) = Text(
    "Gloss couldn’t save this. The phone may be full. Free up some space, then try again.",
    modifier.semantics { liveRegion = LiveRegionMode.Polite },
)

/** Tells the app whether leaving now would lose something; null means that it is not known yet. */
@Composable
fun ReportUnsaved(unsaved: Boolean?, onUnsaved: (Boolean?) -> Unit) {
    val report by rememberUpdatedState(onUnsaved)
    LaunchedEffect(unsaved) { report(unsaved) }
    DisposableEffect(Unit) { onDispose { report(null) } }
}

/** Null unless the reader refused the microphone for good. */
fun settingsAction(state: Dictation.State<*>, open: () -> Unit): (() -> Unit)? = open.takeIf { state.openSettings }
