package io.github.rohandroid14.gloss.data.dictionary

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.storage.StorageManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Read-only lookups in the dictionary that ships inside the app. tools/build_dictionary.py describes the tables. */
class OfflineDictionary(
    context: Context,
    directory: File = File(context.noBackupFilesDir, "dictionary"),
    openAsset: () -> InputStream = { context.assets.open("dictionary.db") },
) : Dictionary {
    private val storage = context.getSystemService(StorageManager::class.java)
    // allocateBytes clears other apps' caches when that makes enough room.
    private val file = DictionaryFile(directory, reserve = { fd, bytes -> storage.allocateBytes(fd, bytes) }, openAsset)
    private val lock = Mutex()
    private var opened: Opened? = null

    override suspend fun prepare() {
        read { it.spellings }
    }

    override suspend fun sourceDate(): String? = read { it.meta("dump_date", Cursor::getString) }

    override suspend fun search(text: String, limit: Int): List<Match> = read { db ->
        val key = dictionaryKey(text)
        if (key.isEmpty()) return@read emptyList()
        val found = LinkedHashMap<Int, String?>()
        fun add(where: String, vararg args: String) {
            if (found.size >= limit) return
            db.rows("SELECT id, word FROM term WHERE $where LIMIT ${limit * 4}", *args) { c -> found.putIfAbsent(c.getInt(0), c.getString(1)) }
        }
        val prefix = arrayOf(key, key + '\uFFFF')
        add("key = ? ORDER BY kind, id", key)
        // Ids run from common to rare. Forms (kind 2) lead to words that may start differently, so they come last.
        add("key > ? AND key < ? AND kind != 2 ORDER BY id", *prefix)
        add("key > ? AND key < ? AND kind = 2 ORDER BY id", *prefix)
        found.entries.take(limit).map { (id, word) -> db.match(id, word) }
    }

    override suspend fun lookup(text: String): Match? = read { db -> db.lookup(dictionaryKey(text)) }

    override suspend fun closest(text: String, limit: Int): List<Match> = read { db ->
        val key = dictionaryKey(text)
        val plain = plainLetters(key)
        val sameSound = HashSet<Int>()
        db.rows("SELECT id FROM sound WHERE code = ?", db.soundCode.of(plain)) { sameSound += it.getInt(0) }
        // "occured" is nearer to "accord" than to "occur", but it is a form of the latter.
        val exact = db.lookup(key) ?: withoutEnding(key).firstNotNullOfOrNull(db::lookup)
        val ids = db.spellings.closest(plain, sameSound, limit + 1)
        (listOfNotNull(exact) + ids.map { db.match(it) }).distinctBy { it.word.lowercase() }.take(limit)
    }

    override suspend fun random(partOfSpeech: String, count: Int, excludingKeys: Set<String>): List<Match> = read { db ->
        val found = LinkedHashMap<Int, Match>()
        for (name in listOf(partOfSpeech, "noun").distinct()) {
            val codes = partOfSpeechCodes(name).toTypedArray()
            val ids = buildList {
                db.rows("SELECT id FROM quiz WHERE pos IN (${codes.joinToString { "?" }})", *codes) { add(it.getInt(0)) }
            }
            for (id in ids.shuffled()) {
                if (found.size >= count) break
                val match = db.match(id)
                if (id in found || dictionaryKey(match.word) in excludingKeys) continue
                found[id] = match.copy(entries = match.entries.sortedByDescending { it.partOfSpeech == name })
            }
        }
        found.values.toList()
    }

    private suspend fun <T> read(block: suspend (Opened) -> T): T = withContext(Dispatchers.IO) {
        var used: Opened? = null
        try {
            block(open().also { used = it })
        } catch (e: Exception) {
            if (!e.isDamage) throw e
            // The copy was damaged. Take a new one from the app, once.
            lock.withLock {
                // Another lookup may have done so already.
                if (opened == null || opened === used) {
                    opened?.db?.close()
                    opened = null
                    file.delete()
                }
            }
            try {
                block(open())
            } catch (e: Exception) {
                throw if (e.isDamage) DictionaryUnavailableException(storageFull = false, neededBytes = 0, e) else e
            }
        }.also { ensureActive() }
    }

    /** Damage shows wherever it happens to be: in the tables, the compressed text or the JSON inside. */
    private val Exception.isDamage: Boolean get() = this !is CancellationException && this !is IOException

    private suspend fun open(): Opened = lock.withLock {
        opened ?: Opened(SQLiteDatabase.openDatabase(file.unpack().path, null, SQLiteDatabase.OPEN_READONLY)).also { opened = it }
    }

    private class Opened(val db: SQLiteDatabase) {
        private val preset = checkNotNull(meta("zdict", Cursor::getBlob))
        val soundCode = SoundCode(Json.decodeFromString(checkNotNull(meta("sound_rules", Cursor::getString))))

        fun <T> meta(name: String, read: Cursor.(Int) -> T): T? =
            db.rawQuery("SELECT value FROM meta WHERE name = ?", arrayOf(name)).use { if (it.moveToFirst()) it.read(0) else null }

        fun rows(sql: String, vararg args: String, row: (Cursor) -> Unit) =
            db.rawQuery(sql, args).use { while (it.moveToNext()) row(it) }

        /** The entry of a headword, shown as [word] when given. */
        fun match(id: Int, word: String? = null): Match =
            db.rawQuery("SELECT word, data FROM entry WHERE id = ?", arrayOf(id.toString())).use {
                check(it.moveToFirst()) { "No entry $id" }
                Match(word ?: it.getString(0), decodeEntries(it.getBlob(1), preset))
            }

        fun lookup(key: String): Match? = keysToTry(key).firstNotNullOfOrNull { candidate ->
            db.rawQuery("SELECT id, word FROM term WHERE key = ? ORDER BY kind, id LIMIT 1", arrayOf(candidate))
                .use { if (it.moveToFirst()) match(it.getInt(0), it.getString(1)) else null }
        }

        /** About 7 MB. */
        val spellings: SpellingIndex by lazy {
            val text = ByteArrayOutputStream()
            rows("SELECT data FROM spelling ORDER BY id") { text.write(inflate(it.getBlob(0))) }
            SpellingIndex(text.toByteArray())
        }
    }
}

private fun withoutEnding(key: String): List<String> = listOf("ed", "ing", "es", "s", "d", "ly")
    .filter { key.endsWith(it) && key.length - it.length >= 4 }
    .map(key::removeSuffix)

/** [key], then the same words written differently: "ad-hoc", "well being", "the reader's", "hot dogs". */
internal fun keysToTry(key: String): List<String> = buildList {
    if (key.isEmpty()) return@buildList
    add(key)
    add(key.replace('-', ' '))
    add(key.replace(' ', '-'))
    add(key.filterNot { it == ' ' || it == '-' })
    add(key.removeSuffix("'s"))
    if (' ' in key) {
        add(key.removeSuffix("s"))
        add(key.removeSuffix("es"))
    }
}.filter { it.isNotEmpty() }.distinct()
