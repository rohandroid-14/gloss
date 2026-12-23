package io.github.rohandroid14.gloss.domain

import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import java.text.Normalizer
import java.util.Locale
import kotlin.math.ceil

/** Stands where a word was taken out. */
const val BLANK = "____"

private val wordPattern = Regex("[\\p{L}\\p{M}]+")
private val accents = Regex("\\p{M}+")
private val articleBeforeBlank = Regex("\\ban?(?=\\s+$BLANK)", RegexOption.IGNORE_CASE)
private val familyEndings =
    setOf("s", "es", "d", "ed", "ing", "r", "er", "st", "est", "ness", "ly", "ful", "less", "y", "ish")
private val commonWords = setOf(
    "the", "and", "for", "from", "with", "without", "that", "this", "than", "then", "which", "who", "whom", "whose",
    "one", "some", "any", "all", "not", "has", "have", "having", "had", "are", "was", "were", "been", "being", "its",
    "his", "her", "their", "them", "they", "into", "onto", "upon", "over", "out", "off", "etc", "such", "very", "more",
    "most", "can", "may", "often", "especially", "used", "usually", "something", "someone", "relating", "pertaining",
)

/** Lower case and without accents, so that "Naïve" and "naive" count as the same word. */
private fun fold(text: String) = accents.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)

internal fun tokens(text: String): List<String> = wordPattern.findAll(text).map { fold(it.value) }.toList()

/** Words that carry the meaning, cut short so that "whispering" and "whisper" match. */
internal fun contentWords(text: String): Set<String> =
    tokens(text).filter { it.length >= 3 && it !in commonWords }.map { it.take(6) }.toSet()

/** The words of a saved term that would give it away; "the" in "beg the question" does not. */
internal fun tellingParts(term: String): List<String> {
    val parts = tokens(term)
    return parts.filter { it.length >= 3 && it !in commonWords }.ifEmpty { parts }
}

/** True when [token] is [part] or belongs to the same word family: "obfuscation" gives away "obfuscate". */
internal fun givesAway(token: String, part: String): Boolean {
    if (token == part) return true
    val shorter = minOf(token.length, part.length)
    if (shorter >= 5 && (part in token || token in part)) return true
    if (part.length == 3) return token.startsWith(part) && token.drop(3) in familyEndings
    return part.length > 3 && token.commonPrefixWith(part).length >= maxOf(4, ceil(part.length * 0.7).toInt())
}

internal fun mentions(tokens: Collection<String>, parts: List<String>): Boolean =
    tokens.any { token -> parts.any { givesAway(token, it) } }

/** Replaces every word in [text] that gives [term] away. */
internal fun mask(text: String, term: String): String {
    val parts = tellingParts(term)
    return wordPattern.replace(text) { match ->
        if (parts.any { givesAway(fold(match.value), it) }) BLANK else match.value
    }
}

/**
 * [sentence] with [term] taken out, also as a plural or a tense, or null when the term is not in it.
 * Too little around the blank to go on also gives null.
 */
internal fun blankOut(sentence: String, term: String, partOfSpeech: String): String? {
    val forms = inflections(term, partOfSpeech).sortedByDescending { it.length }
        .joinToString("|") { form -> form.split(' ').joinToString("\\s+") { Regex.escape(it).replace("'", "\\E['’]\\Q") } }
    val pattern = Regex("(?<![\\p{L}\\p{M}\\d])(?:$forms)(?![\\p{L}\\p{M}\\d])", RegexOption.IGNORE_CASE)
    if (!pattern.containsMatchIn(sentence)) return null
    val masked = mask(pattern.replace(sentence, BLANK), term)
    if (tokens(masked).size < 3) return null
    // "an ____" would rule out every option that starts with a consonant.
    return articleBeforeBlank.replace(masked) { if (it.value.first().isUpperCase()) "A/an" else "a/an" }
}

/** The term and its regular forms. A form nobody uses does no harm, because it is only searched for. */
internal fun inflections(term: String, partOfSpeech: String): Set<String> {
    val words = dictionaryKey(term).split(' ')
    if (words.size == 1) return forms(words[0], partOfSpeech)
    // "begged the question" changes at the start, "red herrings" at the end.
    val start = words.drop(1).joinToString(" ")
    val end = words.dropLast(1).joinToString(" ")
    return forms(words.first(), "verb").map { "$it $start" }.toSet() +
        forms(words.last(), "noun").map { "$end $it" }
}

private fun forms(word: String, partOfSpeech: String): Set<String> = buildSet {
    add(word)
    if (word.length < 2 || !word.last().isLetter()) return@buildSet
    val stem = word.dropLast(1)
    val afterConsonant = word[word.length - 2] !in "aeiou"
    val doubled = if (word.last() !in "aeiouwxy" && !afterConsonant) word + word.last() else word
    if (partOfSpeech !in setOf("adjective", "adverb")) {
        add(word + "s")
        if (word.endsWith("s") || word.endsWith("x") || word.endsWith("z") || word.endsWith("ch") ||
            word.endsWith("sh") || word.endsWith("o")
        ) add(word + "es")
        if (word.endsWith("y") && afterConsonant) add(stem + "ies")
    }
    if (partOfSpeech == "noun") {
        when {
            word.endsWith("us") -> add(word.dropLast(2) + "i")
            word.endsWith("um") || word.endsWith("on") -> add(word.dropLast(2) + "a")
            word.endsWith("is") -> add(word.dropLast(2) + "es")
            word.endsWith("a") -> add(word + "e")
            word.endsWith("fe") -> add(word.dropLast(2) + "ves")
            word.endsWith("f") -> add(stem + "ves")
            word.endsWith("man") -> add(word.dropLast(2) + "en")
        }
    }
    if (partOfSpeech == "verb") {
        addAll(withEnding(word, stem, doubled, afterConsonant, "ed"))
        when {
            word.endsWith("ie") -> add(word.dropLast(2) + "ying")
            word.endsWith("e") -> { add(stem + "ing"); add(word + "ing") }
            else -> { add(word + "ing"); add(doubled + "ing") }
        }
    }
    if (partOfSpeech == "adjective" || partOfSpeech == "adverb") {
        addAll(withEnding(word, stem, doubled, afterConsonant, "er"))
        addAll(withEnding(word, stem, doubled, afterConsonant, "est"))
    }
}

private fun withEnding(word: String, stem: String, doubled: String, afterConsonant: Boolean, ending: String) = when {
    word.endsWith("e") -> setOf(stem + ending)
    word.endsWith("y") && afterConsonant -> setOf(stem + "i" + ending)
    else -> setOf(word + ending, doubled + ending)
}
