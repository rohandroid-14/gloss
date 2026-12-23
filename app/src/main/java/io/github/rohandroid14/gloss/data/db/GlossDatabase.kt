package io.github.rohandroid14.gloss.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import io.github.rohandroid14.gloss.data.backup.BackupDao
import io.github.rohandroid14.gloss.data.backup.SavedWord
import io.github.rohandroid14.gloss.data.backup.reunite
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.domain.Schedule
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

@Dao
interface WordDao {
    /** Returns -1 when the word is already saved. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(word: Word): Long

    @Update
    suspend fun update(word: Word)

    @Query("DELETE FROM word WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM word ORDER BY addedAt DESC, id DESC")
    fun observeAll(): Flow<List<Word>>

    @Query("SELECT * FROM word WHERE id = :id")
    fun observe(id: Long): Flow<Word?>

    @Query("SELECT * FROM word WHERE id = :id")
    suspend fun get(id: Long): Word?

    @Query("SELECT * FROM word WHERE `key` = :key")
    suspend fun findByKey(key: String): Word?

    @Query("SELECT * FROM word WHERE definitionPending")
    suspend fun pending(): List<Word>

    @Insert
    suspend fun insert(review: Review): Long

    @Insert
    suspend fun insertReviews(reviews: List<Review>)

    @Query("SELECT * FROM review ORDER BY reviewedAt, id")
    fun observeReviews(): Flow<List<Review>>

    @Query("SELECT * FROM review WHERE wordId = :wordId ORDER BY reviewedAt, id")
    suspend fun reviewsOf(wordId: Long): List<Review>

    /** Changes one word from its latest stored state, so simultaneous edits don't overwrite each other. */
    @Transaction
    suspend fun change(id: Long, review: Review? = null, edit: (Word) -> Word) {
        update(edit(get(id) ?: return))
        if (review != null) insert(review)
    }

    /**
     * Like [change], for an edit that gives the word another [key]. When a different word already has that key,
     * nothing is written and its id is returned.
     */
    @Transaction
    suspend fun changeKey(id: Long, key: String, edit: (Word) -> Word): Long? {
        val holder = findByKey(key)
        if (holder != null && holder.id != id) return holder.id
        change(id, edit = edit)
        return null
    }

    @Query("DELETE FROM review WHERE id = :id")
    suspend fun deleteReview(id: Long)

    /** Removes the word's newest review, if it is the one made at [reviewedAt], and puts [schedule] back. */
    @Transaction
    suspend fun undoReview(wordId: Long, reviewedAt: Long, schedule: Schedule): Boolean {
        val last = reviewsOf(wordId).maxByOrNull { it.id }?.takeIf { it.reviewedAt == reviewedAt } ?: return false
        deleteReview(last.id)
        change(wordId) { it.copy(schedule = schedule) }
        return true
    }

    /** Brings back a deleted word. If the reader has added it again since, both become one word and nothing is lost. */
    @Transaction
    suspend fun restore(word: Word, reviews: List<Review>) {
        if (insert(word) != -1L) return insertReviews(reviews)
        val added = findByKey(word.key) ?: return
        val merged = reunite(SavedWord(added, reviewsOf(added.id)), SavedWord(word, reviews))
        update(merged.word)
        insertReviews(merged.reviews.filter { it.id == 0L })
    }
}

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromEntries(value: List<DictionaryEntry>): String = json.encodeToString(value)

    @TypeConverter
    fun toEntries(value: String): List<DictionaryEntry> = json.decodeFromString(value)

    @TypeConverter
    fun fromStrings(value: List<String>): String = json.encodeToString(value)

    @TypeConverter
    fun toStrings(value: String): List<String> = json.decodeFromString(value)
}

@Database(entities = [Word::class, Review::class], version = 1)
@TypeConverters(Converters::class)
abstract class GlossDatabase : RoomDatabase() {
    abstract fun words(): WordDao
    abstract fun backup(): BackupDao
}
