package io.github.rohandroid14.gloss.ui.add

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.DictionaryUnavailableException
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.OnlineDictionary
import io.github.rohandroid14.gloss.data.dictionary.OnlineResult
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.domain.sourcesOf
import io.github.rohandroid14.gloss.speech.Dictation
import io.github.rohandroid14.gloss.speech.SpeechInput
import io.github.rohandroid14.gloss.ui.edit.FormField
import io.github.rohandroid14.gloss.ui.edit.WordForm
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the microphone is filling. */
sealed interface AddTarget {
    data object Word : AddTarget
    data object Spelling : AddTarget
    data class Form(val field: FormField) : AddTarget
}

/** The search for a word that the offline dictionary does not have. */
enum class OnlineSearch { NOT_ASKED, LOOKING, NOT_FOUND, UNAVAILABLE }

data class AddState(
    /** Typing or spelling instead of saying the word. */
    val typing: Boolean = false,
    /** The text as typed, or the best guess at what was said. */
    val query: String = "",
    val matches: List<Match> = emptyList(),
    /** The dictionary has answered for [query]. */
    val searched: Boolean = false,
    /** The word to save; without entries when no meaning was found. */
    val chosen: Match? = null,
    /** The reader tapped a match, so the others are put away. */
    val settled: Boolean = false,
    /** Set when the chosen word is already in the library. */
    val existingId: Long? = null,
    val online: OnlineSearch = OnlineSearch.NOT_ASKED,
    val dictionaryProblem: DictionaryUnavailableException? = null,
    val entryIndex: Int = 0,
    val senseIndex: Int = 0,
    val form: WordForm = WordForm(),
    val saved: Boolean = false,
    /** The library could not be written, usually because the phone is full. */
    val saveFailed: Boolean = false,
) {
    val canSave: Boolean get() = chosen != null && existingId == null && !saved
}

class AddViewModel(
    private val dictionary: Dictionary,
    private val online: OnlineDictionary,
    private val words: WordRepository,
    speech: SpeechInput,
    private val kept: SavedStateHandle,
) : ViewModel() {
    private val finder = WordFinder(dictionary)
    private val _state = MutableStateFlow(AddState())
    val state: StateFlow<AddState> = _state.asStateFlow()

    val sources: StateFlow<List<Source>> = words.all.map { sourcesOf(it).take(8) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dictation = Dictation<AddTarget>(
        speech,
        isSlow = { it == AddTarget.Spelling || it is AddTarget.Form },
        isContinuous = { it is AddTarget.Form },
        onHeard = ::heard,
    )

    private var search: Job? = null
    private var saving = false

    private var opened = false

    init {
        kept.get<String>(DRAFT)?.let { restore(Json.decodeFromString(it)) }
    }

    /** True the first time only, and never when a draft came back, so that the screen can start listening. */
    fun justOpened(): Boolean = !opened.also { opened = true }

    fun useKeyboard() {
        dictation.cancel()
        change { it.copy(typing = true) }
    }

    /** Clears the word, but not what was written about it, before it is said or spelled again. */
    fun startOver(target: AddTarget) {
        if (target is AddTarget.Form) return
        search?.cancel()
        change {
            it.copy(typing = target == AddTarget.Spelling, query = "", matches = emptyList(), searched = false).unchosen()
        }
    }

    fun type(text: String) {
        dictation.cancel()
        change { it.copy(typing = true, query = text, searched = false).unchosen() }
        look { find(text) }
    }

    /** Searches again after the dictionary could not be opened. */
    fun retryDictionary() {
        change { it.unchosen() }
        look { find(_state.value.query) }
    }

    private suspend fun find(text: String) {
        val found = finder.typed(text)
        val exact = found.exact?.takeIf { dictionaryKey(it.word) == dictionaryKey(text) }
        change { it.copy(matches = found.matches, searched = text.isNotBlank()) }
        if (exact != null) pick(exact, settled = false)
    }

    private fun heard(target: AddTarget, alternatives: List<String>) {
        if (target is AddTarget.Form) return form { withSpoken(target.field, alternatives.first()) }
        val spoken = alternatives.first().takeIf { target == AddTarget.Word }
        look(spoken) {
            val found = finder.heard(alternatives, spelling = target == AddTarget.Spelling) ?: return@look
            change {
                it.copy(query = found.word, matches = found.matches, searched = true).unchosen()
            }
            if (found.exact != null) pick(found.exact, settled = false) else askOnline()
        }
    }

    fun choose(match: Match) = look { pick(match, settled = true) }

    /** Brings the other matches back after a wrong tap. */
    fun reconsider() = change { it.copy(settled = false) }

    /** For words the offline dictionary does not have. */
    fun lookUpOnline() = look { askOnline() }

    private suspend fun askOnline() {
        val term = _state.value.query.trim()
        if (dictionaryKey(term).isEmpty()) return
        // The word can be saved while this takes its time; the meaning then follows later.
        pick(Match(term, emptyList()), settled = false, OnlineSearch.LOOKING)
        if (_state.value.existingId != null) return change { it.copy(online = OnlineSearch.NOT_ASKED) }
        when (val result = withTimeoutOrNull(ONLINE_TIMEOUT) { online.lookup(term) } ?: OnlineResult.Unavailable) {
            is OnlineResult.Found -> pick(result.match, settled = true)
            OnlineResult.NotFound -> pick(Match(term, emptyList()), settled = false, OnlineSearch.NOT_FOUND)
            OnlineResult.Unavailable -> pick(Match(term, emptyList()), settled = false, OnlineSearch.UNAVAILABLE)
        }
    }

    private suspend fun pick(match: Match, settled: Boolean, online: OnlineSearch = OnlineSearch.NOT_ASKED) {
        val existing = words.find(match.word)
        change {
            it.copy(
                query = if (settled) match.word else it.query,
                chosen = match,
                settled = settled,
                existingId = existing?.id,
                online = online,
                entryIndex = 0,
                senseIndex = 0,
            )
        }
    }

    fun meaning(entryIndex: Int, senseIndex: Int) =
        change { it.copy(entryIndex = entryIndex, senseIndex = senseIndex) }

    fun form(edit: WordForm.() -> WordForm) = change { it.copy(form = it.form.edit()) }

    fun removeExample(index: Int) {
        // The sentences move up, so dictation must not land in the wrong one.
        dictation.cancel()
        form { withoutExample(index) }
    }

    fun save() {
        val current = _state.value
        val match = current.chosen ?: return
        if (saving || !current.canSave) return
        saving = true
        dictation.cancel()
        change { it.copy(saveFailed = false) }
        viewModelScope.launch {
            val form = current.form
            val new = NewWord(
                term = match.word,
                entries = match.entries,
                entryIndex = current.entryIndex,
                senseIndex = current.senseIndex,
                sourceTitle = form.sourceTitle,
                sourceType = form.sourceType,
                note = form.note,
                examples = form.examples,
            )
            val id = try {
                words.add(new)
            } catch (_: SQLiteException) {
                return@launch change { it.copy(saveFailed = true) }
            } finally {
                saving = false
            }
            if (id != null) {
                _state.update { it.copy(saved = true) }
                kept.remove<String>(DRAFT)
            } else {
                // Added elsewhere in the meantime; say so instead of dropping what was written here.
                change { it.copy(existingId = words.find(match.word)?.id) }
            }
        }
    }

    override fun onCleared() = dictation.release()

    /** Runs one search at a time. [spoken] is the word to keep if the dictionary cannot be opened. */
    private fun look(spoken: String? = null, block: suspend () -> Unit) {
        search?.cancel()
        change { it.copy(dictionaryProblem = null) }
        search = viewModelScope.launch {
            try {
                block()
            } catch (problem: DictionaryUnavailableException) {
                change { it.copy(query = spoken ?: it.query, matches = emptyList(), dictionaryProblem = problem) }
                val term = _state.value.query.trim()
                if (dictionaryKey(term).isNotEmpty()) pick(Match(term, emptyList()), settled = false)
            }
        }
    }

    private inline fun change(edit: (AddState) -> AddState) {
        _state.update(edit)
        kept[DRAFT] = Json.encodeToString(Draft.of(_state.value))
    }

    /** Puts everything back after Android closed the app in the background. */
    private fun restore(draft: Draft) {
        if (draft.query.isBlank() && !draft.form.hasText) return
        opened = true
        _state.value = AddState(typing = draft.typing, query = draft.query, form = draft.form)
        look {
            val found = finder.typed(draft.query)
            change { it.copy(matches = found.matches, searched = draft.query.isNotBlank()) }
            val term = draft.chosen ?: return@look
            val match = dictionary.lookup(term)
            if (match != null) {
                pick(match, draft.settled)
                meaning(draft.entryIndex, draft.senseIndex)
            } else {
                askOnline()
                val found = _state.value.chosen
                if (found?.word == term && found.entries.getOrNull(draft.entryIndex)?.senses?.getOrNull(draft.senseIndex) != null) {
                    meaning(draft.entryIndex, draft.senseIndex)
                }
            }
        }
    }

    private companion object {
        const val DRAFT = "draft"
        const val ONLINE_TIMEOUT = 12_000L
    }
}

private fun AddState.unchosen() = copy(
    chosen = null, settled = false, existingId = null, online = OnlineSearch.NOT_ASKED, entryIndex = 0, senseIndex = 0,
)

@Serializable
private data class Draft(
    val typing: Boolean,
    val query: String,
    val chosen: String?,
    val settled: Boolean,
    val entryIndex: Int,
    val senseIndex: Int,
    val form: WordForm,
) {
    companion object {
        fun of(state: AddState) = Draft(
            state.typing, state.query, state.chosen?.word, state.settled, state.entryIndex, state.senseIndex, state.form,
        )
    }
}
