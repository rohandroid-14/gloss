package io.github.rohandroid14.gloss.data.dictionary

data class Match(val word: String, val entries: List<DictionaryEntry>)

/** Lookups that never need the internet. */
interface Dictionary {
    /** Words starting with [text], the exact word first. */
    suspend fun search(text: String, limit: Int = 6): List<Match>

    /** The exact headword, or null. */
    suspend fun lookup(text: String): Match?

    /** Headwords that look or sound like [text], best first: for misspellings and misheard speech. */
    suspend fun closest(text: String, limit: Int = 6): List<Match>

    /** Random ordinary words for wrong quiz answers. */
    suspend fun random(partOfSpeech: String, count: Int, excludingKeys: Set<String>): List<Match>
}

sealed interface OnlineResult {
    data class Found(val match: Match) : OnlineResult

    /** The service answered and does not know the word. */
    data object NotFound : OnlineResult

    /** No connection, timeout or service error; worth trying again later. */
    data object Unavailable : OnlineResult
}

/** Asked only when the offline dictionary has no entry. */
fun interface OnlineDictionary {
    suspend fun lookup(text: String): OnlineResult
}
