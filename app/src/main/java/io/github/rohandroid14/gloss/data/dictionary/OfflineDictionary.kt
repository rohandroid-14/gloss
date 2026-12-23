package io.github.rohandroid14.gloss.data.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Read-only lookups in the dictionary file that ships inside the app. */
class OfflineDictionary(private val context: Context) : Dictionary {
    private val lock = Mutex()
    private var db: SQLiteDatabase? = null

    override suspend fun search(text: String, limit: Int): List<Match> = withContext(Dispatchers.IO) {
        val key = dictionaryKey(text)
        if (key.isEmpty()) return@withContext emptyList()
        val keys = open().rawQuery(
            "SELECT DISTINCT key FROM entry WHERE key >= ? AND key < ? ORDER BY length(key), key LIMIT $limit",
            arrayOf(key, key + '\uFFFF'),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        keys.mapNotNull { lookup(it) }
    }

    override suspend fun lookup(text: String): Match? = withContext(Dispatchers.IO) {
        open().rawQuery(
            "SELECT word, pos, data FROM entry WHERE key = ? ORDER BY id",
            arrayOf(dictionaryKey(text)),
        ).use { c ->
            var word: String? = null
            val entries = buildList {
                while (c.moveToNext()) {
                    if (word == null) word = c.getString(0)
                    add(decodeEntry(c.getString(1), c.getBlob(2)))
                }
            }
            word?.let { Match(it, entries) }
        }
    }

    override suspend fun closest(text: String, limit: Int): List<Match> = search(text, limit)

    override suspend fun random(partOfSpeech: String, count: Int, excludingKeys: Set<String>): List<Match> = emptyList()

    private suspend fun open(): SQLiteDatabase = lock.withLock {
        db ?: SQLiteDatabase.openDatabase(unpack().path, null, SQLiteDatabase.OPEN_READONLY).also { db = it }
    }

    /** SQLite cannot read a file inside the APK, so it is copied out once per dictionary version. */
    private fun unpack(): File {
        val dir = File(context.noBackupFilesDir, "dictionary").apply { mkdirs() }
        val target = File(dir, "v$VERSION.db")
        if (!target.exists()) {
            val partial = File(dir, "partial")
            context.assets.open("dictionary.db").use { input -> partial.outputStream().use(input::copyTo) }
            dir.listFiles().orEmpty().filter { it != partial }.forEach(File::delete)
            check(partial.renameTo(target)) { "Could not store the dictionary" }
        }
        return target
    }

    private companion object {
        /** Raise this whenever assets/dictionary.db changes. */
        const val VERSION = 1
    }
}
