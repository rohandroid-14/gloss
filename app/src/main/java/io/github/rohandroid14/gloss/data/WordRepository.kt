package io.github.rohandroid14.gloss.data

import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.db.WordDao
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import kotlinx.coroutines.flow.Flow

class WordRepository(private val dao: WordDao, private val now: () -> Long = System::currentTimeMillis) {
    val all: Flow<List<Word>> = dao.observeAll()

    fun observe(id: Long): Flow<Word?> = dao.observe(id)

    suspend fun find(term: String): Word? = dao.findByKey(dictionaryKey(term))

    /** Returns false when the word is already in the library; the saved card is left untouched. */
    suspend fun add(term: String, entries: List<DictionaryEntry>, source: String, note: String): Boolean =
        dao.insert(
            Word(
                term = term,
                key = dictionaryKey(term),
                entries = entries,
                source = source.trim(),
                note = note.trim(),
                addedAt = now(),
            ),
        ) != -1L
}
