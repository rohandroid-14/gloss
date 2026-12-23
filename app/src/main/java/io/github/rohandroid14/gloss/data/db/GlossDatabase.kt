package io.github.rohandroid14.gloss.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

/** A saved word. [entries] is a copy of the dictionary text, so dictionary updates never alter a card. */
@Entity(tableName = "word", indices = [Index("key", unique = true)])
data class Word(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    val key: String,
    val entries: List<DictionaryEntry>,
    val source: String = "",
    val note: String = "",
    val addedAt: Long,
) {
    val meaning: String get() = entries.firstOrNull()?.senses?.firstOrNull()?.gloss.orEmpty()
}

@Dao
interface WordDao {
    /** Returns -1 when the word is already saved. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(word: Word): Long

    @Query("SELECT * FROM word ORDER BY addedAt DESC, id DESC")
    fun observeAll(): Flow<List<Word>>

    @Query("SELECT * FROM word WHERE id = :id")
    fun observe(id: Long): Flow<Word?>

    @Query("SELECT * FROM word WHERE `key` = :key")
    suspend fun findByKey(key: String): Word?
}

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromEntries(value: List<DictionaryEntry>): String = json.encodeToString(value)

    @TypeConverter
    fun toEntries(value: String): List<DictionaryEntry> = json.decodeFromString(value)
}

@Database(entities = [Word::class], version = 1)
@TypeConverters(Converters::class)
abstract class GlossDatabase : RoomDatabase() {
    abstract fun words(): WordDao
}
