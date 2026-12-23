package io.github.rohandroid14.gloss.ui.edit

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.VoiceTools
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.PrimaryButton
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun EditWordScreen(
    app: GlossApp,
    id: Long,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onUnsaved: (Boolean?) -> Unit = {},
    tools: VoiceTools = VoiceTools(),
) {
    val model = viewModel { EditViewModel(id, app.dictionary, app.words, tools.speech(app), createSavedStateHandle()) }
    val state by model.state.collectAsStateWithLifecycle()
    val sources by model.sources.collectAsStateWithLifecycle()
    val dictation by model.dictation.state.collectAsStateWithLifecycle()
    val mic = tools.mic(model.dictation::answer)
    val activity = LocalActivity.current
    var leavingFor by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(state.done, state.missing) { if (state.done || state.missing) onBack() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (activity?.isChangingConfigurations != true) model.dictation.cancel() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (dictation.openSettings && mic.granted) model.dictation.cancel() }

    ReportUnsaved(if (state.word == null) null else state.changed && !state.done, onUnsaved)

    val leave = { if (state.changed) leavingFor = BACK else onBack() }
    BackHandler(enabled = state.changed && !state.done) { leavingFor = BACK }
    leavingFor?.let { destination ->
        DiscardDialog("Discard your changes?", "The word stays as it was.", { leavingFor = null }, {
            leavingFor = null
            if (destination == BACK) onBack() else onOpen(destination)
        })
    }
    val listen = { target: EditTarget ->
        app.speaker.stop()
        if (mic.granted) model.dictation.listen(target)
        else {
            model.dictation.awaitPermission(target)
            mic.ask()
        }
    }

    Column(Modifier.fillMaxSize().background(Gloss.colors.background).safeDrawingPadding().imePadding()) {
        Row(Modifier.padding(start = 14.dp, top = 4.dp)) { BarButton(GlossIcons.Close, "Close", leave) }
        val word = state.word ?: return@Column
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 26.dp)) {
            Spacer(Modifier.height(12.dp))
            Text("Edit", style = GlossType.Small)
            FittedWord(word.term, style = GlossType.Title)
            Rule(Modifier.padding(top = 14.dp, bottom = 20.dp))
            if (word.definitionPending || state.respelled) {
                val hearing = if (dictation.target == EditTarget.Spelling) dictation.hearing else Hearing.Off
                SpellingFields(
                    word = word,
                    state = state,
                    hearing = hearing,
                    openSettings = settingsAction(dictation, mic::openSettings),
                    onSpeak = { if (hearing.active) model.dictation.finish() else listen(EditTarget.Spelling) },
                    onType = model::respell,
                    onChoose = model::choose,
                    onMeaning = model::correctedMeaning,
                    onKeep = model::keepSpelling,
                )
            } else {
                MeaningPicker(word.term, word.entries, state.meaning.entry, state.meaning.sense, model::meaning)
            }
            Rule(Modifier.padding(top = 20.dp, bottom = 20.dp))
            WordFormFields(
                form = state.form,
                sources = sources,
                voice = FormVoice(
                    target = (dictation.target as? EditTarget.Form)?.field,
                    hearing = dictation.hearing,
                    openSettings = settingsAction(dictation, mic::openSettings),
                    listen = { listen(EditTarget.Form(it)) },
                    finish = model.dictation::finish,
                ),
                onForm = { model.form(it) },
                onRemoveExample = model::removeExample,
            )
            Spacer(Modifier.height(20.dp))
        }
        if (state.saveFailed) SaveFailed(Modifier.padding(horizontal = 26.dp))
        val wide = Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp)
        val taken = state.correction?.takenBy
        if (taken != null) {
            PrimaryButton("Open ${state.correction?.term}", { if (state.formChanged) leavingFor = taken else onOpen(taken) }, wide)
        } else {
            PrimaryButton("Save changes", { if (state.changed) model.save() else onBack() }, wide, enabled = state.canSave)
        }
    }
}

/** Word ids start at 1. */
private const val BACK = 0L
