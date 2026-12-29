package io.github.rohandroid14.gloss.ui.edit

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.Respelled
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.domain.sourcesOf
import io.github.rohandroid14.gloss.speech.Dictation
import io.github.rohandroid14.gloss.speech.SpeechInput
import io.github.rohandroid14.gloss.ui.add.Found
import io.github.rohandroid14.gloss.ui.add.WordFinder
import java.io.IOException
import kotlinx.coroutines.Job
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

/** What the microphone is filling. */
sealed interface EditTarget {
    data object Spelling : EditTarget
    data class Form(val field: FormField) : EditTarget
}

/** A new spelling for a word that was saved without a meaning. */
data class Correction(
    val text: String,
    val matches: List<Match> = emptyList(),
    /** The dictionary has answered for [text]. */
    val searched: Boolean = false,
    /** The dictionary could not be read, so nothing is known about [text]. */
    val unreadable: Boolean = false,
    val chosen: Match? = null,
    val meaning: MeaningChoice = MeaningChoice(0, 0),
    /** Another word in the library that already has this spelling. */
    val takenBy: Long? = null,
) {
    /** The spelling to save. */
    val term: String get() = chosen?.word ?: text.trim()
}

data class EditState(
    /** The word as stored now; null while loading. */
    val word: Word? = null,
    val missing: Boolean = false,
    val form: WordForm = WordForm(),
    /** Null until the reader picks another meaning. */
    val picked: MeaningChoice? = null,
    /** Null until the reader touches the spelling. */
    val correction: Correction? = null,
    val done: Boolean = false,
    /** The library could not be written, usually because the phone is full. */
    val saveFailed: Boolean = false,
) {
    val meaning: MeaningChoice get() = picked ?: MeaningChoice(word?.entryIndex ?: 0, word?.senseIndex ?: 0)

    val respelled: Boolean
        get() = word != null && correction != null && (correction.term != word.term || correction.chosen != null)

    val formChanged: Boolean get() = word != null && form.tidy() != WordForm.of(word)

    val changed: Boolean
        get() = word != null && (formChanged || respelled || meaning != MeaningChoice(word.entryIndex, word.senseIndex))

    val canSave: Boolean get() = correction == null || dictionaryKey(correction.term).isNotEmpty()
}

class EditViewModel(
    private val id: Long,
    private val dictionary: Dictionary,
    private val words: WordRepository,
    speech: SpeechInput,
    private val kept: SavedStateHandle,
) : ViewModel() {
    private val finder = WordFinder(dictionary)
    private val _state = MutableStateFlow(EditState())
    val state: StateFlow<EditState> = _state.asStateFlow()

    val sources: StateFlow<List<Source>> = words.all.map { sourcesOf(it).take(8) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Slow for the spelling, because it is often said letter by letter, and for form fields during continuous dictation.
    val dictation = Dictation<EditTarget>(
        speech,
        isSlow = { it == EditTarget.Spelling || it is EditTarget.Form },
        isContinuous = { it is EditTarget.Form },
    ) { target, heard ->
        when (target) {
            is EditTarget.Form -> form { withSpoken(target.field, heard.first()) }
            EditTarget.Spelling -> look(heard.first(), typing = false) { finder.corrected(heard) }
        }
    }

    private var search: Job? = null
    private var saving = false

    init {
        viewModelScope.launch {
            // Stays subscribed, because a missing definition can arrive while the reader is writing.
            words.observe(id).collect { word ->
                val first = _state.value.word == null
                _state.update {
                    when {
                        word == null -> it.copy(missing = !it.done)
                        first -> it.copy(word = word, form = WordForm.of(word))
                        else -> it.copy(word = word)
                    }
                }
                if (first && word != null) restore()
            }
        }
    }

    fun form(edit: WordForm.() -> WordForm) = change { it.copy(form = it.form.edit()) }

    fun meaning(entryIndex: Int, senseIndex: Int) = change { it.copy(picked = MeaningChoice(entryIndex, senseIndex)) }

    fun removeExample(index: Int) {
        dictation.cancel()
        form { withoutExample(index) }
    }

    /** Shows what the dictionary has for a new spelling as it is typed. */
    fun respell(text: String) {
        dictation.cancel()
        change { it.copy(correction = Correction(text)) }
        look(text, typing = true) { finder.typed(text) }
    }

    fun choose(match: Match) {
        search?.cancel()
        search = viewModelScope.launch { pick(match) }
    }

    fun correctedMeaning(entryIndex: Int, senseIndex: Int) =
        correct { it.copy(meaning = MeaningChoice(entryIndex, senseIndex)) }

    /** Goes back to the stored spelling. */
    fun keepSpelling() {
        search?.cancel()
        dictation.cancel()
        change { it.copy(correction = null) }
    }

    fun save() {
        if (saving || _state.value.word == null || !_state.value.canSave) return
        saving = true
        dictation.cancel()
        _state.update { it.copy(saveFailed = false) }
        viewModelScope.launch {
            try {
                store()
            } catch (_: SQLiteException) {
                _state.update { it.copy(saveFailed = true) }
            } finally {
                saving = false
            }
        }
    }

    private suspend fun store() {
        // A quick tap after typing must not miss that the dictionary has the word.
        search?.join()
        val current = _state.value
        val form = current.form.tidy()
        val withForm = { word: Word ->
            word.copy(
                sourceTitle = form.sourceTitle, sourceType = form.sourceType, note = form.note, examples = form.examples,
            )
        }
        val correction = current.correction?.takeIf { current.respelled }
        if (correction == null) {
            words.edit(id) { word ->
                withForm(word).copy(
                    entryIndex = current.picked?.entry ?: word.entryIndex,
                    senseIndex = current.picked?.sense ?: word.senseIndex,
                )
            }
            return finish()
        }
        val result = words.respell(
            id = id,
            term = correction.term,
            entries = correction.chosen?.entries.orEmpty(),
            entryIndex = correction.meaning.entry,
            senseIndex = correction.meaning.sense,
            replaceMeaning = current.word?.definitionPending == false,
            edit = withForm,
        )
        when (result) {
            Respelled.Saved -> finish()
            is Respelled.Taken -> correct { it.copy(takenBy = result.id) }
            // The stored word arrives through observe, and the screen then asks which one to keep.
            Respelled.MeaningArrived -> Unit
            Respelled.Missing -> _state.update { it.copy(missing = true) }
        }
    }

    override fun onCleared() = dictation.release()

    private fun finish() {
        kept.remove<String>(DRAFT)
        _state.update { it.copy(done = true) }
    }

    /** Looks up [text] and shows the answer; with [typing], the text itself is left as it is. */
    private fun look(text: String, typing: Boolean, find: suspend () -> Found?) {
        search?.cancel()
        search = viewModelScope.launch {
            val found = try {
                find() ?: return@launch
            } catch (_: IOException) {
                change { it.copy(correction = Correction(text, searched = true, unreadable = true)) }
                return@launch checkTaken()
            }
            val shown = if (typing) text else found.word
            change { it.copy(correction = Correction(shown, found.matches, searched = shown.isNotBlank())) }
            // While typing, "ran" on the way to "random" must not turn into "run".
            val exact = found.exact?.takeIf { !typing || dictionaryKey(it.word) == dictionaryKey(text) }
            if (exact != null) pick(exact) else checkTaken()
        }
    }

    private suspend fun pick(match: Match) {
        correct {
            // Leaves a trailing space alone, or the cursor would jump while typing.
            val text = if (dictionaryKey(it.text) == dictionaryKey(match.word)) it.text else match.word
            it.copy(text = text, chosen = match, meaning = MeaningChoice(0, 0))
        }
        checkTaken()
    }

    private suspend fun checkTaken() {
        val term = _state.value.correction?.term ?: return
        val holder = words.find(term)?.id?.takeIf { it != id }
        correct { it.copy(takenBy = holder) }
    }

    private inline fun correct(edit: (Correction) -> Correction) = change { it.copy(correction = it.correction?.let(edit)) }

    private inline fun change(edit: (EditState) -> EditState) {
        _state.update(edit)
        val state = _state.value
        val correction = state.correction
        kept[DRAFT] = Json.encodeToString(
            Draft(state.form, state.picked, correction?.text, correction?.chosen?.word, correction?.meaning),
        )
    }

    /** Puts the changes back after Android closed the app in the background. */
    private suspend fun restore() {
        val draft = kept.get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) } ?: return
        _state.update { it.copy(form = draft.form, picked = draft.picked) }
        val spelling = draft.spelling ?: return
        change { it.copy(correction = Correction(spelling)) }
        (draft.chosen ?: spelling).let { text -> look(text, typing = true) { finder.typed(text) } }
        search?.join()
        if (draft.chosen != null && draft.meaning != null) correctedMeaning(draft.meaning.entry, draft.meaning.sense)
    }

    @Serializable
    private data class Draft(
        val form: WordForm,
        val picked: MeaningChoice?,
        val spelling: String? = null,
        val chosen: String? = null,
        val meaning: MeaningChoice? = null,
    )

    private companion object {
        const val DRAFT = "draft"
    }
}
