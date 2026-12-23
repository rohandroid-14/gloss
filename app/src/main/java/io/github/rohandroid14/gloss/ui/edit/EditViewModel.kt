package io.github.rohandroid14.gloss.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.domain.sourcesOf
import io.github.rohandroid14.gloss.speech.Dictation
import io.github.rohandroid14.gloss.speech.SpeechInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which meaning is chosen: entries[entry].senses[sense]. */
@Serializable
data class MeaningChoice(val entry: Int, val sense: Int)

data class EditState(
    /** The word as stored now; null while loading. */
    val word: Word? = null,
    val missing: Boolean = false,
    val form: WordForm = WordForm(),
    /** Null until the reader picks another meaning. */
    val picked: MeaningChoice? = null,
    val done: Boolean = false,
) {
    val meaning: MeaningChoice get() = picked ?: MeaningChoice(word?.entryIndex ?: 0, word?.senseIndex ?: 0)

    val changed: Boolean
        get() = word != null && (form.tidy() != WordForm.of(word) || meaning != MeaningChoice(word.entryIndex, word.senseIndex))
}

class EditViewModel(
    private val id: Long,
    private val words: WordRepository,
    speech: SpeechInput,
    private val kept: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(EditState())
    val state: StateFlow<EditState> = _state.asStateFlow()

    val sources: StateFlow<List<Source>> = words.all.map { sourcesOf(it).take(8) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dictation = Dictation<FormField>(speech) { field, heard -> form { withSpoken(field, heard.first()) } }

    private var saving = false

    init {
        viewModelScope.launch {
            // Stays subscribed, because a missing definition can arrive while the reader is writing.
            words.observe(id).collect { word ->
                val first = _state.value.word == null
                _state.update {
                    when {
                        word == null -> it.copy(missing = !it.done)
                        first -> it.copy(word = word, form = WordForm.of(word)).restored()
                        else -> it.copy(word = word)
                    }
                }
            }
        }
    }

    fun form(edit: WordForm.() -> WordForm) = change { it.copy(form = it.form.edit()) }

    fun meaning(entryIndex: Int, senseIndex: Int) = change { it.copy(picked = MeaningChoice(entryIndex, senseIndex)) }

    fun removeExample(index: Int) {
        dictation.cancel()
        form { withoutExample(index) }
    }

    fun save() {
        val current = _state.value
        if (saving || current.word == null) return
        saving = true
        dictation.cancel()
        viewModelScope.launch {
            val form = current.form.tidy()
            words.edit(id) { word ->
                word.copy(
                    entryIndex = current.picked?.entry ?: word.entryIndex,
                    senseIndex = current.picked?.sense ?: word.senseIndex,
                    sourceTitle = form.sourceTitle,
                    sourceType = form.sourceType,
                    note = form.note,
                    examples = form.examples,
                )
            }
            kept.remove<String>(DRAFT)
            _state.update { it.copy(done = true) }
        }
    }

    override fun onCleared() = dictation.release()

    private inline fun change(edit: (EditState) -> EditState) {
        _state.update(edit)
        kept[DRAFT] = Json.encodeToString(Draft(_state.value.form, _state.value.picked))
    }

    private fun EditState.restored(): EditState {
        val draft = kept.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) } ?: return this
        return copy(form = draft.form, picked = draft.picked)
    }

    @Serializable
    private data class Draft(val form: WordForm, val picked: MeaningChoice?)

    private companion object {
        const val DRAFT = "draft"
    }
}
