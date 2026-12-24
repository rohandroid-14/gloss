package io.github.rohandroid14.gloss.ui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.LibraryQuery
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.domain.matching
import io.github.rohandroid14.gloss.domain.sourcesOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.json.Json

data class LibraryState(
    val total: Int,
    val due: Int,
    /** Words that fit [query], in order. */
    val shown: List<Word>,
    val sources: List<Source>,
    val query: LibraryQuery,
    val now: Long,
)

class LibraryViewModel(
    private val words: WordRepository,
    private val kept: SavedStateHandle,
    background: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _query = MutableStateFlow(
        kept.get<String>(QUERY)?.let { Json.decodeFromString<LibraryQuery>(it) } ?: LibraryQuery(),
    )

    /** Kept apart from [state], so typing never waits for the list. */
    val query: StateFlow<LibraryQuery> = _query.asStateFlow()

    /** Words become due while the app stays open. */
    private val clock = flow {
        while (true) {
            emit(words.now())
            delay(60_000)
        }
    }

    /** Null while loading, so the empty message never flashes. */
    val state: StateFlow<LibraryState?> = combine(words.all, _query, clock) { all, query, now ->
        LibraryState(all.size, all.count { it.isDue(now) }, all.matching(query), sourcesOf(all), query, now)
    }.flowOn(background).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun search(query: LibraryQuery) = search { query }

    /** Works on the latest query, which the screen may not have received yet. */
    fun search(edit: LibraryQuery.() -> LibraryQuery) {
        kept[QUERY] = Json.encodeToString(_query.updateAndGet(edit))
    }

    private companion object {
        const val QUERY = "query"
    }
}
