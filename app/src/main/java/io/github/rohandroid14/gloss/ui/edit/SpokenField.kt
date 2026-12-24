package io.github.rohandroid14.gloss.ui.edit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.SpeechProblem
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.components.RoundButton
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

/**
 * What a text field shows. Screens hand typed text back a moment later, when the reader may have typed more. Showing
 * that older text would lose letters, so only text that did not come from this field replaces what is shown.
 */
internal class TypedText(text: String) {
    var shown by mutableStateOf(text)
        private set
    private var received = text

    /** Typed, but not handed back yet. */
    private val underWay = ArrayDeque<String>()

    fun type(text: String) {
        if (text != shown) underWay += text
        shown = text
    }

    fun receive(text: String) {
        if (text == received) return
        received = text
        val index = underWay.indexOf(text)
        if (index >= 0) {
            // Quick changes may be handed back as one.
            repeat(index + 1) { underWay.removeFirst() }
        } else {
            underWay.clear()
            shown = text
        }
    }
}

/** The app's plain text input: no box, just text. [label] is read out by screen readers. */
@Composable
fun PlainField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    label: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    onSearch: (() -> Unit)? = null,
) {
    val typed = remember { TypedText(value) }
    typed.receive(value)
    BasicTextField(
        value = typed.shown,
        onValueChange = {
            typed.type(it)
            onChange(it)
        },
        modifier = modifier.semantics { contentDescription = label },
        textStyle = style.copy(color = Gloss.colors.ink),
        singleLine = singleLine,
        cursorBrush = SolidColor(Gloss.colors.ink),
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        decorationBox = { input ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (typed.shown.isEmpty()) {
                    Text(hint, style = style, color = Gloss.colors.ink.copy(alpha = 0.65f), maxLines = if (singleLine) 1 else 2)
                }
                input()
            }
        },
    )
}

/** A text input that can also be spoken into. */
@Composable
fun SpokenField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    hint: String,
    hearing: Hearing,
    onMic: () -> Unit,
    openSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    fieldModifier: Modifier = Modifier,
    end: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).heightIn(min = 48.dp).padding(end = 10.dp), contentAlignment = Alignment.CenterStart) {
                PlainField(value, onChange, hint, label, GlossType.Large, fieldModifier.fillMaxWidth(), singleLine, capitalization)
            }
            RoundButton(
                icon = if (hearing.active) GlossIcons.Check else GlossIcons.Mic,
                label = if (hearing.active) "Finish speaking" else "Speak: ${label.lowercase()}",
                onClick = onMic,
                filled = hearing.active,
                outlined = true,
            )
            end()
        }
        Rule()
        val message = when (hearing) {
            Hearing.Starting -> "One moment"
            is Hearing.Listening -> hearing.partial.ifEmpty { "Listening" }
            is Hearing.Failed -> hearing.problem.title + ". " + hearing.problem.help(openSettings != null)
            else -> null
        }
        if (message != null) {
            Text(message, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = GlossType.Small)
        }
        if (hearing is Hearing.Failed && openSettings != null) LinkButton("Open settings", openSettings)
    }
}

val SpeechProblem.title: String
    get() = when (this) {
        SpeechProblem.NO_SPEECH -> "I didn’t hear anything"
        SpeechProblem.NO_MATCH -> "I didn’t catch that"
        SpeechProblem.NO_PERMISSION -> "The microphone is off"
        SpeechProblem.NO_RECOGNIZER -> "Voice input isn’t available"
        SpeechProblem.NO_ENGLISH -> "English voice input isn’t installed"
        SpeechProblem.NETWORK -> "No connection"
        SpeechProblem.BUSY -> "The microphone is busy"
        SpeechProblem.OTHER -> "Voice input stopped"
    }

/** What to do next. [inSettings] when only the settings page can turn the microphone on. */
fun SpeechProblem.help(inSettings: Boolean = false): String = when (this) {
    SpeechProblem.NO_SPEECH -> "Try again, a little closer to the phone."
    SpeechProblem.NO_MATCH -> "Try again, or type it."
    SpeechProblem.NO_PERMISSION ->
        if (inSettings) "Open settings, then Permissions, and allow the microphone. You can always type instead."
        else "Allow it so Gloss can hear you. You can always type instead."
    SpeechProblem.NO_RECOGNIZER -> "This phone has no speech recognition app. Type instead."
    SpeechProblem.NO_ENGLISH -> "Your phone may offer to download it. Until then, type instead."
    SpeechProblem.NETWORK -> "This phone needs the internet to understand speech. Type instead, or try again later."
    SpeechProblem.BUSY -> "Another app may be using it. Wait a moment, then try again."
    SpeechProblem.OTHER -> "Try again, or type it."
}
