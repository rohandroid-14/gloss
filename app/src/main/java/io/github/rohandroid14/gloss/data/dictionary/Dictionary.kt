package io.github.rohandroid14.gloss.data.dictionary

import java.io.IOException

data class Match(val word: String, val entries: List<DictionaryEntry>)

/**
 * Lookups that never need the internet.
 *
 * The first call after an install or update unpacks the dictionary, which can take a few seconds.
 * Every function throws [DictionaryUnavailableException] when that fails; calling again tries again.
 */
interface Dictionary {
    /** Words starting with [text], the exact word (or the headword of an inflected form) first, then common words first. */
    suspend fun search(text: String, limit: Int = 6): List<Match>

    /**
     * The headword for [text], or null. Inflected forms lead to their headword (ran to run); regional spellings
     * keep the reader's spelling (colour stays colour, with the entries of color).
     */
    suspend fun lookup(text: String): Match?

    /** Headwords that look or sound like [text], best first: for misspellings and misheard speech. */
    suspend fun closest(text: String, limit: Int = 6): List<Match>

    /**
     * Random ordinary words for wrong quiz answers. The first entry of each is a [partOfSpeech] with a usable
     * first meaning. Parts of speech with too few words are topped up with nouns.
     */
    suspend fun random(partOfSpeech: String, count: Int, excludingKeys: Set<String>): List<Match>

    /** Unpacks the dictionary ahead of the first lookup. */
    suspend fun prepare() = Unit

    /** Date of the Wiktionary copy the dictionary was made from, as yyyy-mm-dd. */
    suspend fun sourceDate(): String? = null
}

/** The dictionary could not be unpacked. [storageFull] means that freeing [neededBytes] will help. */
class DictionaryUnavailableException(val storageFull: Boolean, val neededBytes: Long, cause: Throwable?) :
    IOException(if (storageFull) "Not enough free space for the dictionary" else "Could not unpack the dictionary", cause)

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
