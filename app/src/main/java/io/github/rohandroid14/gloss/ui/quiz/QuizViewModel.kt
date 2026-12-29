package io.github.rohandroid14.gloss.ui.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.domain.QuizBuilder
import io.github.rohandroid14.gloss.domain.QuizQuestion
import io.github.rohandroid14.gloss.domain.QuizSession
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.returnLabel
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class QuizState(
    val loading: Boolean = true,
    /** Null once every question is answered, or when no question could be made. */
    val question: QuizQuestion? = null,
    /** Counts the questions shown, so that a tap meant for one never lands on the next. */
    val turn: Int = 0,
    val progress: String = "",
    /** The option tapped once awaiting confirmation, or null. */
    val pending: Int? = null,
    /** The option tapped, or null while the question is open. */
    val chosen: Int? = null,
    /** When the word is back, such as "in 4 days". */
    val back: String = "",
    val right: Int = 0,
    val total: Int = 0,
    val missed: List<Word> = emptyList(),
) {
    val correct: Boolean get() = question != null && chosen == question.answer
}

/** [saving] outlives the screen, so an answer given just before leaving is still stored. */
class QuizViewModel(
    dictionary: Dictionary,
    private val words: WordRepository,
    private val saving: CoroutineScope,
    private val random: Random = Random.Default,
    background: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _state = MutableStateFlow(QuizState())
    val state: StateFlow<QuizState> = _state.asStateFlow()

    private var session = QuizSession(emptyList())
    private var asked = emptyMap<Long, Word>()

    /** True while an answer is being stored and for a moment after each change, when a second tap is a slip. */
    private var busy = true

    init {
        viewModelScope.launch {
            val all = words.all.first()
            session = QuizSession(withContext(background) { QuizBuilder(dictionary, random).build(all, words.now()) })
            val ids = session.questions.map { it.wordId }.toSet()
            asked = all.filter { it.id in ids }.associateBy { it.id }
            show()
        }
    }

    fun tap(turn: Int, option: Int) {
        val shown = _state.value
        if (shown.question == null || busy || shown.turn != turn || shown.chosen != null) return
        if (shown.pending != option) {
            _state.update { it.copy(pending = option) }
            return
        }
        answer(turn, option)
    }

    fun answer(turn: Int, option: Int) {
        val shown = _state.value
        val question = shown.question ?: return
        if (busy || shown.turn != turn || shown.chosen != null) return
        busy = true
        val correct = option == question.answer
        viewModelScope.launch {
            saving.launch { store(question.wordId, correct) }.join()
            val word = words.observe(question.wordId).first()
            session = session.answered(correct, random)
            _state.update {
                it.copy(
                    pending = null,
                    chosen = option,
                    back = word?.let { stored -> returnLabel(stored.schedule.dueAt, words.now()) }.orEmpty(),
                )
            }
            settle()
        }
    }

    fun next() {
        if (busy || _state.value.chosen == null) return
        busy = true
        session = session.next()
        viewModelScope.launch { show() }
    }

    private suspend fun store(wordId: Long, correct: Boolean) {
        val due = words.observe(wordId).first()?.isDue(words.now()) ?: return
        if (correct) words.recordReview(wordId, Rating.GOOD, ReviewKind.QUIZ, reschedule = due)
        else words.recordReview(wordId, Rating.AGAIN, ReviewKind.QUIZ)
    }

    private suspend fun show() {
        _state.update {
            QuizState(
                loading = false,
                question = session.current,
                turn = it.turn + 1,
                progress = session.progress,
                right = session.right,
                total = session.planned,
                missed = session.missed.mapNotNull(asked::get),
            )
        }
        settle()
    }

    private suspend fun settle() {
        delay(SETTLE_MS)
        busy = false
    }

    companion object {
        /** Longer than a double tap; Next appears close to the last option. */
        const val SETTLE_MS = 350L
    }
}
