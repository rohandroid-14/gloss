package io.github.rohandroid14.gloss.data.backup

import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

@Serializable
data class SavedWord(val word: Word, val reviews: List<Review> = emptyList())

/** The whole library as one JSON file. New optional fields are fine; raise [VERSION] when old apps would misread it. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long,
    val words: List<SavedWord>,
) {
    companion object {
        const val FORMAT = "gloss-backup"
        const val VERSION = 1
    }
}

/** Why a file cannot be imported. [message] is shown to the reader. */
class BackupProblem(override val message: String, cause: Throwable? = null) : Exception(message, cause) {
    companion object {
        const val NOT_A_BACKUP = "That file isn’t a Gloss backup. Choose one that Gloss exported. Nothing was changed."
        const val DAMAGED = "That backup is damaged or incomplete. Try another copy. Nothing was changed."
        const val NEWER = "That backup comes from a newer version of Gloss. Update Gloss, then try again. Nothing was changed."
    }
}

@Serializable
private data class Header(val format: String? = null, val version: Int = 0)

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true // Files must keep their meaning if a default changes later.
}

@OptIn(ExperimentalSerializationApi::class)
fun writeBackup(file: BackupFile, out: OutputStream) = json.encodeToStream(file, out)

/** Reads and checks a backup. [open] is called more than once. Throws [BackupProblem] when the file is unusable. */
@OptIn(ExperimentalSerializationApi::class)
fun readBackup(open: () -> InputStream): BackupFile {
    // The format name is near the start, so a file cut short can be told apart from an unrelated one.
    val start = open().bufferedReader().use { input -> CharArray(200).let { String(it, 0, maxOf(0, input.read(it))) } }
    val unreadable = if (BackupFile.FORMAT in start) BackupProblem.DAMAGED else BackupProblem.NOT_A_BACKUP
    try {
        val header = open().use { json.decodeFromStream<Header>(it) }
        if (header.format != BackupFile.FORMAT) throw BackupProblem(BackupProblem.NOT_A_BACKUP)
        if (header.version > BackupFile.VERSION) throw BackupProblem(BackupProblem.NEWER)
        return open().use { json.decodeFromStream<BackupFile>(it) }.also(::check)
    } catch (e: SerializationException) {
        throw BackupProblem(unreadable, e)
    } catch (e: IllegalArgumentException) {
        throw BackupProblem(unreadable, e)
    }
}

private fun check(file: BackupFile) {
    val sound = file.version >= 1 && file.words.all { (word, reviews) ->
        dictionaryKey(word.term).isNotEmpty() &&
            word.addedAt > 0 && word.entryIndex >= 0 && word.senseIndex >= 0 &&
            word.schedule.run { ease > 0 && intervalDays >= 0 && repetitions >= 0 && lapses >= 0 } &&
            reviews.all { it.reviewedAt > 0 }
    }
    if (!sound) throw BackupProblem(BackupProblem.DAMAGED)
}
