package io.github.rohandroid14.gloss.ui.add

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.speech.Dictation
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.MicAccess
import io.github.rohandroid14.gloss.speech.SpeechProblem
import io.github.rohandroid14.gloss.speech.VoiceTools
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.components.PrimaryButton
import io.github.rohandroid14.gloss.ui.components.RoundButton
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.edit.DiscardDialog
import io.github.rohandroid14.gloss.ui.edit.FormVoice
import io.github.rohandroid14.gloss.ui.edit.MeaningPicker
import io.github.rohandroid14.gloss.ui.edit.PlainField
import io.github.rohandroid14.gloss.ui.edit.ReportUnsaved
import io.github.rohandroid14.gloss.ui.edit.SaveFailed
import io.github.rohandroid14.gloss.ui.edit.WordFormFields
import io.github.rohandroid14.gloss.ui.edit.help
import io.github.rohandroid14.gloss.ui.edit.settingsAction
import io.github.rohandroid14.gloss.ui.edit.title
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun AddScreen(
    app: GlossApp,
    onClose: () -> Unit,
    onOpen: (Long) -> Unit,
    onUnsaved: (Boolean?) -> Unit = {},
    tools: VoiceTools = VoiceTools(),
) {
    val model = viewModel {
        AddViewModel(app.dictionary, app.online, app.words, tools.speech(app), createSavedStateHandle())
    }
    val state by model.state.collectAsStateWithLifecycle()
    val sources by model.sources.collectAsStateWithLifecycle()
    val dictation by model.dictation.state.collectAsStateWithLifecycle()
    val mic = tools.mic(model.dictation::answer)
    val activity = LocalActivity.current
    val focusManager = LocalFocusManager.current
    var leaving by rememberSaveable { mutableStateOf(false) }

    val listen = { target: AddTarget ->
        if (target !is AddTarget.Form) focusManager.clearFocus()
        app.speaker.stop() // or the microphone would hear it
        model.startOver(target)
        if (mic.granted) model.dictation.listen(target)
        else {
            model.dictation.awaitPermission(target)
            mic.ask()
        }
    }
    LaunchedEffect(Unit) { if (model.justOpened()) listen(AddTarget.Word) }
    LaunchedEffect(state.saved) { if (state.saved) onClose() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (activity?.isChangingConfigurations != true) model.dictation.cancel() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (dictation.openSettings && mic.granted) model.dictation.cancel() }

    // The X is a deliberate tap, but a back swipe can be an accident, so it protects more.
    val unsaved = !state.saved && (state.canSave || state.form.hasText)
    ReportUnsaved(unsaved, onUnsaved)
    BackHandler(enabled = unsaved) { leaving = true }
    if (leaving) {
        val word = state.chosen?.word
        DiscardDialog(
            title = if (word != null) "Leave without saving $word?" else "Leave without saving?",
            text = "What you added here will be lost.",
            onKeep = { leaving = false },
            onDiscard = {
                leaving = false
                onClose()
            },
        )
    }

    Column(Modifier.fillMaxSize().background(Gloss.colors.green).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 26.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BarButton(GlossIcons.Close, "Close", { if (state.form.hasText) leaving = true else onClose() })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (state.typing) TypedWord(state, dictation, model) else SpokenWord(state, dictation, mic)
            Column(Modifier.padding(horizontal = 26.dp)) {
                state.dictionaryProblem?.let { DictionaryProblem(it, model::retryDictionary) }
                Matches(state, model::choose, model::lookUpOnline, model::reconsider)
                if (state.chosen != null) Details(state, sources, dictation, model, mic, listen)
                Spacer(Modifier.height(20.dp))
            }
        }
        if (state.saveFailed) SaveFailed(Modifier.padding(horizontal = 26.dp))
        ChosenMeaning(state) {
            focusManager.clearFocus()
            model.choose(it)
        }
        if (!state.typing) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
                LinkButton("Type or spell instead", model::useKeyboard, alignment = Alignment.Center)
            }
        }
        Actions(state, dictation, model, mic, listen, onOpen)
    }
}

/** The word field, for typing and for letters said one by one. */
@Composable
private fun TypedWord(state: AddState, dictation: Dictation.State<AddTarget>, model: AddViewModel) {
    val focus = remember { FocusRequester() }
    val spelling = dictation.target == AddTarget.Spelling
    LaunchedEffect(Unit) { if (state.chosen == null && !spelling) focus.requestFocus() }
    if (spelling && dictation.hearing.active) SoundWaves(dictation.hearing, Modifier.fillMaxWidth().height(140.dp))
    Column(Modifier.padding(horizontal = 26.dp)) {
        Spacer(Modifier.height(20.dp))
        val hearing = dictation.hearing
        val message = when {
            !spelling -> "Which word did you meet?"
            hearing is Hearing.Listening && hearing.partial.isNotEmpty() -> hearing.partial
            hearing is Hearing.Listening -> "Say the letters, like L, A, C"
            hearing is Hearing.Starting -> "One moment"
            hearing is Hearing.Failed -> hearing.problem.title + ". " + hearing.problem.help(dictation.openSettings)
            else -> "Which word did you meet?"
        }
        Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        PlainField(
            value = state.query,
            onChange = model::type,
            hint = if (spelling && hearing.active) "" else "Type it here",
            label = "Word",
            style = GlossType.Title.copy(fontSize = 48.sp, lineHeight = 60.sp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRequester(focus),
            capitalization = KeyboardCapitalization.None,
            onSearch = {
                val first = state.matches.firstOrNull()
                if (first != null && dictionaryKey(first.word) == dictionaryKey(state.query)) model.choose(first)
                else if (state.query.isNotBlank()) model.lookUpOnline()
            },
        )
        Rule()
    }
}

/** The drawing, "I heard" and the big word. */
@Composable
private fun SpokenWord(state: AddState, dictation: Dictation.State<AddTarget>, mic: MicAccess) {
    val hearing = if (dictation.target == AddTarget.Word) dictation.hearing else Hearing.Off
    if (!state.settled) SoundWaves(hearing, Modifier.fillMaxWidth().height(230.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        Spacer(Modifier.height(if (state.settled) 12.dp else 24.dp))
        when {
            hearing is Hearing.Starting -> Say("One moment", label = "Getting the microphone ready")
            hearing is Hearing.Listening && hearing.partial.isNotEmpty() -> BigWord("I hear", hearing.partial)
            hearing is Hearing.Listening -> Say("Say the word", label = "Listening")
            hearing is Hearing.Failed -> Say(hearing.problem.title, help = hearing.problem.help(dictation.openSettings))
            state.query.isNotEmpty() -> {
                val word = state.chosen?.word ?: state.query
                val same = dictionaryKey(word) == dictionaryKey(state.query)
                BigWord(if (same) "I heard" else "I heard “${state.query}”", word)
                Rule(Modifier.padding(top = 16.dp))
            }
            else -> Say("Say the word", help = if (mic.granted) "Tap the button when you’re ready." else "Gloss needs the microphone to hear you.")
        }
    }
}

@Composable
private fun BigWord(label: String, word: String) {
    Text(label)
    FittedWord(word)
}

@Composable
private fun Say(title: String, label: String? = null, help: String? = null) {
    if (label != null) Text(label, Modifier.padding(bottom = 6.dp))
    Text(title, style = GlossType.Title)
    if (help != null) Text(help, Modifier.padding(top = 12.dp))
}

@Composable
private fun Details(
    state: AddState,
    sources: List<Source>,
    dictation: Dictation.State<AddTarget>,
    model: AddViewModel,
    mic: MicAccess,
    listen: (AddTarget) -> Unit,
) {
    val chosen = state.chosen ?: return
    Spacer(Modifier.height(24.dp))
    if (state.existingId != null) {
        Text("${chosen.word} is already in your library.", style = GlossType.Large)
        return
    }
    if (chosen.entries.isNotEmpty()) {
        MeaningPicker(chosen.word, chosen.entries, state.entryIndex, state.senseIndex, model::meaning)
        Spacer(Modifier.height(30.dp))
    }
    WordFormFields(
        form = state.form,
        sources = sources,
        voice = FormVoice(
            target = (dictation.target as? AddTarget.Form)?.field,
            hearing = dictation.hearing,
            openSettings = settingsAction(dictation, mic::openSettings),
            listen = { listen(AddTarget.Form(it)) },
            finish = model.dictation::finish,
        ),
        onForm = { model.form(it) },
        onRemoveExample = model::removeExample,
    )
}

/** Shows which meaning would be saved while the list of meanings is still further down, below the other matches. */
@Composable
private fun ChosenMeaning(state: AddState, onChange: (Match) -> Unit) {
    val chosen = state.chosen ?: return
    val count = chosen.entries.sumOf { it.senses.size }
    if (state.settled || !state.canSave || count < 2) return
    val meaning = chosen.entries.getOrNull(state.entryIndex)?.senses?.getOrNull(state.senseIndex) ?: return
    Rule()
    Row(Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(meaning.gloss, Modifier.weight(1f).padding(end = 16.dp), style = GlossType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        LinkButton("$count meanings", { onChange(chosen) }, alignment = Alignment.CenterEnd)
    }
}

/** "Done" appears where the button that opened this screen was, so the second tap of a double tap does not count. */
private const val DOUBLE_TAP = 400L

/** The main action, always at the bottom within reach of a thumb. */
@Composable
private fun Actions(
    state: AddState,
    dictation: Dictation.State<AddTarget>,
    model: AddViewModel,
    mic: MicAccess,
    listen: (AddTarget) -> Unit,
    onOpen: (Long) -> Unit,
) {
    val chosen = state.chosen
    val existing = state.existingId
    val wordHearing = if (dictation.target is AddTarget.Form) Hearing.Off else dictation.hearing
    val problem = (wordHearing as? Hearing.Failed)?.problem
    val shownAt = remember { SystemClock.uptimeMillis() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        val wide = Modifier.weight(1f)
        when {
            existing != null && chosen != null -> PrimaryButton("Open ${chosen.word}", { onOpen(existing) }, wide)
            chosen != null -> PrimaryButton(
                if (chosen.entries.isEmpty()) "Save anyway" else "Save ${chosen.word}", model::save, wide,
            )
            wordHearing.active -> PrimaryButton("Done", { if (SystemClock.uptimeMillis() - shownAt > DOUBLE_TAP) model.dictation.finish() }, wide)
            problem == SpeechProblem.NO_PERMISSION && dictation.openSettings -> PrimaryButton("Open settings", mic::openSettings, wide)
            state.typing -> PrimaryButton("Spell it aloud", { listen(AddTarget.Spelling) }, wide)
            problem == SpeechProblem.NO_RECOGNIZER -> PrimaryButton("Type the word", model::useKeyboard, wide)
            problem != null || state.query.isNotEmpty() -> PrimaryButton("Try again", { listen(AddTarget.Word) }, wide)
            else -> PrimaryButton("Start listening", { listen(AddTarget.Word) }, wide)
        }
        if (chosen != null || state.typing) {
            RoundButton(GlossIcons.Mic, "Say the word", { listen(AddTarget.Word) }, size = 66.dp)
        } else {
            RoundButton(GlossIcons.Keyboard, "Type the word instead", model::useKeyboard, size = 66.dp)
        }
    }
}
