package io.github.rohandroid14.gloss.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.NewWord
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.Match
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddState(
    val query: String = "",
    val matches: List<Match> = emptyList(),
    val searched: Boolean = false,
    val chosen: Match? = null,
    /** Set when the chosen word is already in the library. */
    val existingId: Long? = null,
    val source: String = "",
    val note: String = "",
    val saved: Boolean = false,
)

class AddViewModel(
    private val dictionary: Dictionary,
    private val words: WordRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AddState())
    val state: StateFlow<AddState> = _state.asStateFlow()
    private var search: Job? = null
    private var saving = false

    fun type(text: String) {
        search?.cancel()
        _state.update { it.copy(query = text, chosen = null, existingId = null, searched = false) }
        search = viewModelScope.launch {
            val matches = dictionary.search(text)
            _state.update { it.copy(matches = matches, searched = text.isNotBlank()) }
        }
    }

    fun choose(match: Match) {
        search?.cancel()
        viewModelScope.launch {
            val existing = words.find(match.word)
            _state.update { it.copy(query = match.word, chosen = match, existingId = existing?.id) }
        }
    }

    fun source(text: String) = _state.update { it.copy(source = text) }

    fun note(text: String) = _state.update { it.copy(note = text) }

    fun save() {
        val current = _state.value
        val match = current.chosen ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            words.add(NewWord(match.word, match.entries, sourceTitle = current.source, note = current.note))
            _state.update { it.copy(saved = true) }
        }
    }
}
