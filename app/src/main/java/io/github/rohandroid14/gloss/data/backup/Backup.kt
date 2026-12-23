package io.github.rohandroid14.gloss.data.backup

import androidx.room.Dao
import androidx.room.Query
import androidx.room.withTransaction
import io.github.rohandroid14.gloss.data.db.GlossDatabase
import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.Word
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Dao
interface BackupDao {
    @Query("SELECT * FROM word ORDER BY addedAt, id")
    suspend fun words(): List<Word>

    @Query("SELECT * FROM review ORDER BY reviewedAt, id")
    suspend fun reviews(): List<Review>
}

/** Moves the whole library to and from one file. */
class Backup(private val database: GlossDatabase, private val now: () -> Long) {
    /** Returns the number of words written. [open] is called only once the library has been read. */
    suspend fun export(open: () -> OutputStream): Int = withContext(Dispatchers.IO) {
        val file = BackupFile(exportedAt = now(), words = database.withTransaction { library() })
        open().buffered().use { writeBackup(file, it) }
        file.words.size
    }

    suspend fun read(open: () -> InputStream): BackupFile = withContext(Dispatchers.IO) {
        readBackup { open().buffered() }
    }

    /** What [import] would do now. */
    suspend fun preview(file: BackupFile): ImportSummary =
        planImport(database.withTransaction { library() }, file).summary

    /** Adds and merges everything, or nothing at all if something goes wrong. Never deletes. */
    suspend fun import(file: BackupFile): ImportSummary = database.withTransaction {
        val plan = planImport(library(), file)
        val dao = database.words()
        plan.added.forEach { (word, reviews) ->
            val id = dao.insert(word)
            check(id != -1L) { "Already saved: ${word.key}" }
            dao.insertReviews(reviews.map { it.copy(wordId = id) })
        }
        plan.updated.forEach { (word, reviews) ->
            dao.update(word)
            dao.insertReviews(reviews.filter { it.id == 0L })
        }
        plan.summary
    }

    private suspend fun library(): List<SavedWord> {
        val reviews = database.backup().reviews().groupBy { it.wordId }
        return database.backup().words().map { SavedWord(it, reviews[it.id].orEmpty()) }
    }
}
