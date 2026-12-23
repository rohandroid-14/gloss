package io.github.rohandroid14.gloss.data

import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.db.WordDao
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.ReviewScheduler
import io.github.rohandroid14.gloss.domain.Schedule
import kotlinx.coroutines.flow.Flow

/** What the add screen collects. Empty [entries] means the definition is still to be found. */
data class NewWord(
    val term: String,
    val entries: List<DictionaryEntry>,
    val entryIndex: Int = 0,
    val senseIndex: Int = 0,
    val sourceTitle: String = "",
    val sourceType: SourceType = SourceType.BOOK,
    val note: String = "",
    val examples: List<String> = emptyList(),
)

/** A removed word with its history, kept so that a delete can be undone. */
data class DeletedWord(val word: Word, val reviews: List<Review>)

sealed interface Respelled {
    data object Saved : Respelled

    /** Another word already has this spelling; nothing was changed. */
    data class Taken(val id: Long) : Respelled

    /** The old spelling got a meaning in the meantime; nothing was changed. */
    data object MeaningArrived : Respelled

    /** The word was deleted. */
    data object Missing : Respelled
}

class WordRepository(private val dao: WordDao, val now: () -> Long = System::currentTimeMillis) {
    /** Newest first. */
    val all: Flow<List<Word>> = dao.observeAll()

    /** Oldest first. */
    val reviews: Flow<List<Review>> = dao.observeReviews()

    fun observe(id: Long): Flow<Word?> = dao.observe(id)

    suspend fun find(term: String): Word? = dao.findByKey(dictionaryKey(term))

    suspend fun pending(): List<Word> = dao.pending()

    /** Returns the new id, or null when the word is already saved; the saved card is left untouched. */
    suspend fun add(new: NewWord): Long? {
        val time = now()
        val id = dao.insert(
            Word(
                term = new.term.trim(),
                key = dictionaryKey(new.term),
                entries = new.entries,
                entryIndex = new.entryIndex,
                senseIndex = new.senseIndex,
                sourceTitle = new.sourceTitle.trim(),
                sourceType = new.sourceType,
                note = new.note.trim(),
                examples = new.examples.map(String::trim).filter(String::isNotEmpty),
                addedAt = time,
                definitionPending = new.entries.isEmpty(),
                schedule = Schedule(dueAt = time),
            ),
        )
        return id.takeIf { it != -1L }
    }

    /** Applies [edit] to the stored word. */
    suspend fun edit(id: Long, edit: (Word) -> Word) = dao.change(id, edit = edit)

    /**
     * Corrects the spelling of a word that was saved without a meaning. Empty [entries] keep it waiting for one.
     * A meaning that arrived for the old spelling is replaced only with [replaceMeaning], when the reader has seen it.
     * [edit] changes the rest of the word in the same step.
     */
    suspend fun respell(
        id: Long,
        term: String,
        entries: List<DictionaryEntry>,
        entryIndex: Int = 0,
        senseIndex: Int = 0,
        replaceMeaning: Boolean = false,
        edit: (Word) -> Word = { it },
    ): Respelled {
        val key = dictionaryKey(term)
        require(key.isNotEmpty()) { "A word needs a spelling" }
        val time = now()
        var result: Respelled = Respelled.Missing
        val holder = dao.changeKey(id, key) { stored ->
            if (!stored.definitionPending && !replaceMeaning) {
                result = Respelled.MeaningArrived
                return@changeKey stored
            }
            result = Respelled.Saved
            edit(stored).copy(
                term = term.trim(),
                key = key,
                entries = entries,
                entryIndex = entryIndex,
                senseIndex = senseIndex,
                definitionPending = entries.isEmpty(),
                schedule = if (entries.isEmpty()) stored.schedule else stored.schedule.copy(dueAt = time),
            )
        }
        return if (holder != null) Respelled.Taken(holder) else result
    }

    suspend fun delete(id: Long): DeletedWord? {
        val word = dao.get(id) ?: return null
        return DeletedWord(word, dao.reviewsOf(id)).also { dao.delete(id) }
    }

    suspend fun restore(deleted: DeletedWord) = dao.restore(deleted.word, deleted.reviews)

    /** Logs a review. With [reschedule] false the word keeps its current due date. */
    suspend fun recordReview(id: Long, rating: Rating, kind: ReviewKind, reschedule: Boolean = true) {
        val time = now()
        dao.change(id, Review(wordId = id, reviewedAt = time, rating = rating, kind = kind)) { word ->
            if (reschedule) word.copy(schedule = ReviewScheduler.next(word.schedule, rating, time)) else word
        }
    }

    /**
     * Takes back the review made at [reviewedAt] and returns the word to [schedule], as it was before.
     * Does nothing and returns false when the word has been reviewed again since.
     */
    suspend fun undoReview(id: Long, reviewedAt: Long, schedule: Schedule): Boolean =
        dao.undoReview(id, reviewedAt, schedule)
}
