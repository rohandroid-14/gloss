package io.github.rohandroid14.gloss.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.domain.LearningState
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.Schedule
import kotlinx.serialization.Serializable

enum class SourceType(val label: String) {
    BOOK("Book"), ARTICLE("Article"), VIDEO("Video"), PODCAST("Podcast"), OTHER("Other")
}

/** A saved word. [entries] is a copy of the dictionary text, so dictionary updates never alter a card. */
@Serializable
@Entity(tableName = "word", indices = [Index("key", unique = true), Index("dueAt")])
data class Word(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    /** Always dictionaryKey(term). */
    val key: String,
    val entries: List<DictionaryEntry> = emptyList(),
    /** The meaning the reader actually met: entries[entryIndex].senses[senseIndex]. */
    val entryIndex: Int = 0,
    val senseIndex: Int = 0,
    val sourceTitle: String = "",
    val sourceType: SourceType = SourceType.BOOK,
    val note: String = "",
    /** The reader's own sentences. */
    val examples: List<String> = emptyList(),
    val addedAt: Long,
    /** Saved without a definition; a background task fills it in when online. */
    val definitionPending: Boolean = false,
    @Embedded val schedule: Schedule,
) {
    val entry: DictionaryEntry? get() = entries.getOrNull(entryIndex) ?: entries.firstOrNull()
    val sense: Sense? get() = entry?.let { it.senses.getOrNull(senseIndex) ?: it.senses.firstOrNull() }

    /** The chosen meaning, or an empty string while the definition is pending. */
    val meaning: String get() = sense?.gloss.orEmpty()
    val state: LearningState get() = schedule.state

    fun isDue(now: Long): Boolean = !definitionPending && schedule.dueAt <= now
}

enum class ReviewKind { FLASHCARD, QUIZ }

@Serializable
@Entity(
    tableName = "review",
    foreignKeys = [ForeignKey(Word::class, ["id"], ["wordId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("wordId"), Index("reviewedAt")],
)
data class Review(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val wordId: Long,
    val reviewedAt: Long,
    val rating: Rating,
    val kind: ReviewKind,
)
