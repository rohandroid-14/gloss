package io.github.rohandroid14.gloss.ui.add

import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.domain.looksSpelled
import io.github.rohandroid14.gloss.domain.spelledWords

/** [word] is what the reader said or typed, and [exact] its dictionary entry if there is one. */
data class Found(val word: String, val exact: Match?, val matches: List<Match>)

/** Turns typed or misheard text into dictionary words, the likeliest first. */
class WordFinder(private val dictionary: Dictionary, private val limit: Int = 6) {
    suspend fun typed(text: String): Found {
        val word = text.trim()
        val exact = dictionary.lookup(word)
        val matches = (listOfNotNull(exact) + dictionary.search(word, limit)).distinctWords()
        return Found(word, exact, matches.ifEmpty { similar(word) })
    }

    /** [alternatives] are the recognizer's guesses, best first; [spelling] when letters were asked for. */
    suspend fun heard(alternatives: List<String>, spelling: Boolean = false): Found? {
        val guesses = alternatives.flatMap { said ->
            if (spelling || looksSpelled(said)) spelledWords(said)
            // Unfamiliar words are often heard as two: "la conic".
            else listOf(said, said.filterNot(Char::isWhitespace))
        }.map(::dictionaryKey).filter(String::isNotEmpty).distinct()
        if (guesses.isEmpty()) return null

        val known = guesses.mapNotNull { guess -> dictionary.lookup(guess)?.let { guess to it } }
        val best = known.firstOrNull()
        val word = best?.first ?: guesses.first()
        val matches = known.map { it.second } + similar(word)
        return Found(word, best?.second, matches.distinctWords())
    }

    /** For correcting a spelling, where the reader may say the word or its letters. */
    suspend fun corrected(alternatives: List<String>): Found? {
        val said = heard(alternatives)
        if (said?.exact != null) return said
        val spelled = heard(alternatives, spelling = true)
        val letters = alternatives.firstOrNull().orEmpty().trim().contains(' ')
        return if (spelled != null && (spelled.exact != null || letters)) spelled else said
    }

    private suspend fun similar(word: String) = if (word.length < 3) emptyList() else dictionary.closest(word, limit)

    private fun List<Match>.distinctWords() = distinctBy { dictionaryKey(it.word) }.take(limit)
}
