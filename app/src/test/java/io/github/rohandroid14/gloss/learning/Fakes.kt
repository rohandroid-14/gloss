package io.github.rohandroid14.gloss.learning

import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.db.WordDao
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.domain.Schedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Behaves like the database, in memory. */
class InMemoryWordDao(words: List<Word> = emptyList()) : WordDao {
    val words = MutableStateFlow(words)
    val reviews = MutableStateFlow(emptyList<Review>())

    override suspend fun insert(word: Word): Long {
        if (words.value.any { it.key == word.key }) return -1
        val id = if (word.id != 0L) word.id else (words.value.maxOfOrNull { it.id } ?: 0) + 1
        words.update { it + word.copy(id = id) }
        return id
    }

    override suspend fun update(word: Word) = words.update { all -> all.map { if (it.id == word.id) word else it } }

    override suspend fun delete(id: Long) {
        words.update { all -> all.filter { it.id != id } }
        reviews.update { all -> all.filter { it.wordId != id } }
    }

    override fun observeAll(): Flow<List<Word>> = words

    override fun observe(id: Long): Flow<Word?> = words.map { all -> all.find { it.id == id } }

    override suspend fun get(id: Long): Word? = words.value.find { it.id == id }

    override suspend fun findByKey(key: String): Word? = words.value.find { it.key == key }

    override suspend fun pending(): List<Word> = words.value.filter { it.definitionPending }

    override suspend fun insert(review: Review): Long {
        val id = (reviews.value.maxOfOrNull { it.id } ?: 0) + 1
        reviews.update { it + review.copy(id = id) }
        return id
    }

    override suspend fun insertReviews(reviews: List<Review>) = this.reviews.update { it + reviews }

    override fun observeReviews(): Flow<List<Review>> = reviews

    override suspend fun reviewsOf(wordId: Long): List<Review> = reviews.value.filter { it.wordId == wordId }

    override suspend fun deleteReview(id: Long) = reviews.update { all -> all.filter { it.id != id } }
}

/** Offers [stock] in order; may have fewer words than asked for, like the real one. */
class FakeDictionary(private val stock: List<Match> = emptyList()) : Dictionary {
    override suspend fun search(text: String, limit: Int): List<Match> = emptyList()

    override suspend fun lookup(text: String): Match? = null

    override suspend fun closest(text: String, limit: Int): List<Match> = emptyList()

    override suspend fun random(partOfSpeech: String, count: Int, excludingKeys: Set<String>): List<Match> =
        stock.filter { match ->
            match.entries.any { it.partOfSpeech == partOfSpeech } && dictionaryKey(match.word) !in excludingKeys
        }.take(count)
}

fun entry(partOfSpeech: String, vararg meanings: String, synonyms: List<String> = emptyList()) =
    DictionaryEntry(partOfSpeech, senses = meanings.map { Sense(it) }, synonyms = synonyms)

fun match(term: String, partOfSpeech: String, vararg meanings: String) =
    Match(term, listOf(entry(partOfSpeech, *meanings)))

fun word(
    id: Long,
    term: String,
    entry: DictionaryEntry?,
    examples: List<String> = emptyList(),
    note: String = "",
    schedule: Schedule = Schedule(dueAt = 0),
) = Word(
    id = id,
    term = term,
    key = dictionaryKey(term),
    entries = listOfNotNull(entry),
    examples = examples,
    note = note,
    addedAt = id,
    definitionPending = entry == null,
    schedule = schedule,
)

val nouns = listOf(
    "perfidy" to "A deliberate breach of trust",
    "susurrus" to "A whispering or rustling sound",
    "petrichor" to "The scent of first rain",
    "wanderlust" to "A strong desire to travel",
    "sycophant" to "One who flatters powerful people for gain",
    "sonder" to "Realizing that strangers live complex lives",
    "limerence" to "An involuntary romantic infatuation",
    "ennui" to "Listless boredom",
    "gossamer" to "A fine film of cobwebs",
    "zenith" to "The highest point in the sky",
    "bulwark" to "A defensive wall",
    "cacophony" to "A harsh mixture of noises",
)
