package io.github.rohandroid14.gloss.capture

import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.db.WordDao
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.speech.Hearing
import io.github.rohandroid14.gloss.speech.SpeechInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

fun entry(vararg glosses: String, pos: String = "noun") = DictionaryEntry(pos, senses = glosses.map { Sense(it) })

fun word(term: String, addedAt: Long = 0, dueAt: Long = addedAt, edit: Word.() -> Word = { this }) = Word(
    term = term,
    key = dictionaryKey(term),
    entries = listOf(entry("meaning of $term")),
    addedAt = addedAt,
    schedule = Schedule(dueAt),
).edit()

class FakeDictionary(
    private val words: Map<String, List<DictionaryEntry>>,
    private val forms: Map<String, String> = emptyMap(),
    private val close: Map<String, List<String>> = emptyMap(),
) : Dictionary {
    constructor(vararg words: String) : this(words.associateWith { listOf(entry("meaning of $it")) })

    private fun match(word: String) = Match(word, words.getValue(word))

    override suspend fun search(text: String, limit: Int): List<Match> {
        val key = dictionaryKey(text)
        return if (key.isEmpty()) emptyList() else words.keys.filter { it.startsWith(key) }.sortedBy { it.length }.take(limit).map(::match)
    }

    override suspend fun lookup(text: String): Match? =
        dictionaryKey(text).let { forms[it] ?: it }.takeIf { it in words }?.let(::match)

    override suspend fun closest(text: String, limit: Int): List<Match> = close[dictionaryKey(text)].orEmpty().map(::match)

    override suspend fun random(partOfSpeech: String, count: Int, excludingKeys: Set<String>): List<Match> = emptyList()
}

class FakeWordDao(vararg start: Word) : WordDao {
    val stored = MutableStateFlow(start.mapIndexed { i, word -> if (word.id == 0L) word.copy(id = i + 1L) else word })
    private val reviews = MutableStateFlow(emptyList<Review>())

    override suspend fun insert(word: Word): Long {
        if (stored.value.any { it.key == word.key }) return -1
        val id = if (word.id != 0L) word.id else (stored.value.maxOfOrNull { it.id } ?: 0) + 1
        stored.value += word.copy(id = id)
        return id
    }

    override suspend fun update(word: Word) {
        check(stored.value.none { it.key == word.key && it.id != word.id }) { "Two words with the key ${word.key}" }
        stored.value = stored.value.map { if (it.id == word.id) word else it }
    }

    override suspend fun delete(id: Long) {
        stored.value = stored.value.filter { it.id != id }
    }

    override fun observeAll(): Flow<List<Word>> =
        stored.map { all -> all.sortedWith(compareByDescending<Word> { it.addedAt }.thenByDescending { it.id }) }

    override fun observe(id: Long): Flow<Word?> = stored.map { all -> all.find { it.id == id } }
    override suspend fun get(id: Long): Word? = stored.value.find { it.id == id }
    override suspend fun findByKey(key: String): Word? = stored.value.find { it.key == key }
    override suspend fun pending(): List<Word> = stored.value.filter { it.definitionPending }

    override suspend fun insert(review: Review): Long {
        val id = (reviews.value.maxOfOrNull { it.id } ?: 0) + 1
        reviews.value += review.copy(id = id)
        return id
    }

    override suspend fun deleteReview(id: Long) {
        reviews.value = reviews.value.filter { it.id != id }
    }

    override suspend fun insertReviews(reviews: List<Review>) {
        this.reviews.value += reviews
    }

    override fun observeReviews(): Flow<List<Review>> = reviews
    override suspend fun reviewsOf(wordId: Long): List<Review> = reviews.value.filter { it.wordId == wordId }
}

class FakeSpeech : SpeechInput {
    private var onChange: ((Hearing) -> Unit)? = null
    var slowly = false
    var released = false
    val listening get() = onChange != null

    override fun listen(slowly: Boolean, onChange: (Hearing) -> Unit) {
        this.slowly = slowly
        this.onChange = onChange
        onChange(Hearing.Starting)
    }

    fun report(hearing: Hearing) {
        val listener = checkNotNull(onChange) { "Not listening" }
        if (!hearing.active) onChange = null
        listener(hearing)
    }

    fun say(vararg alternatives: String) = report(Hearing.Heard(alternatives.toList()))

    override fun finish() = Unit

    override fun cancel() {
        onChange = null
    }

    override fun release() {
        cancel()
        released = true
    }
}
