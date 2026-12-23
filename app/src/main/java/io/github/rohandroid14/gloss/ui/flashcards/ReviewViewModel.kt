package io.github.rohandroid14.gloss.ui.flashcards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.ReviewScheduler
import io.github.rohandroid14.gloss.domain.ReviewSession
import io.github.rohandroid14.gloss.domain.Schedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReviewState(
    val loading: Boolean = true,
    /** Null once every card is done. */
    val word: Word? = null,
    /** Counts the cards shown, so that a tap meant for one card never lands on the next. */
    val turn: Int = 0,
    val flipped: Boolean = false,
    val progress: String = "",
    val gaps: Map<Rating, String> = emptyMap(),
    val canUndo: Boolean = false,
    val total: Int = 0,
    /** Words that needed Again, for the summary. */
    val missed: List<Word> = emptyList(),
)

/** [saving] outlives the screen, so a rating given just before leaving is still stored. */
class ReviewViewModel(private val words: WordRepository, private val saving: CoroutineScope) : ViewModel() {
    private class Undo(val wordId: Long, val reviewedAt: Long, val schedule: Schedule, val session: ReviewSession)

    private val _state = MutableStateFlow(ReviewState())
    val state: StateFlow<ReviewState> = _state.asStateFlow()

    private var session = ReviewSession(emptyList())
    private var undo: Undo? = null
    private val missedWords = mutableMapOf<Long, Word>()

    /** True while a rating is being stored and for a moment after each change, when a second tap is a slip. */
    private var busy = true

    init {
        viewModelScope.launch {
            val now = words.now()
            session = ReviewSession(words.all.first().filter { it.isDue(now) }.sortedBy { it.schedule.dueAt }.map { it.id })
            show(flipped = false)
        }
    }

    fun flip() {
        val word = _state.value.word ?: return
        if (busy || _state.value.flipped) return
        busy = true
        _state.update { it.copy(flipped = true, gaps = ReviewScheduler.preview(word.schedule, words.now())) }
        viewModelScope.launch { settle() }
    }

    fun rate(turn: Int, rating: Rating) {
        val shown = _state.value
        val word = shown.word ?: return
        if (busy || !shown.flipped || shown.turn != turn) return
        busy = true
        viewModelScope.launch {
            saving.launch { words.recordReview(word.id, rating, ReviewKind.FLASHCARD) }.join()
            val stored = words.observe(word.id).first()
            undo = stored?.schedule?.lastReviewedAt?.let { Undo(word.id, it, word.schedule, session) }
            if (rating == Rating.AGAIN) missedWords[word.id] = word
            session = session.rated(rating)
            show(flipped = false)
        }
    }

    /** Takes back the last rating and shows that card's answer again. */
    fun undo() {
        val last = undo ?: return
        if (busy) return
        busy = true
        undo = null
        viewModelScope.launch {
            saving.launch { words.undoReview(last.wordId, last.reviewedAt, last.schedule) }.join()
            session = last.session
            show(flipped = true)
        }
    }

    private suspend fun show(flipped: Boolean) {
        var word = session.current?.let { words.observe(it).first() }
        while (word == null && session.current != null) {
            session = session.dropped()
            word = session.current?.let { words.observe(it).first() }
        }
        _state.update {
            ReviewState(
                loading = false,
                word = word,
                turn = it.turn + 1,
                flipped = flipped && word != null,
                progress = session.progress,
                gaps = if (flipped && word != null) ReviewScheduler.preview(word.schedule, words.now()) else emptyMap(),
                canUndo = undo != null,
                total = session.total,
                missed = session.missed.mapNotNull(missedWords::get),
            )
        }
        settle()
    }

    private suspend fun settle() {
        delay(SETTLE_MS)
        busy = false
    }

    companion object {
        /** Longer than a double tap; the next button often appears under the same finger. */
        const val SETTLE_MS = 350L
    }
}
