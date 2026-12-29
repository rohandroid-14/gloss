package io.github.rohandroid14.gloss.domain

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

private val sentenceSplit = Regex("(?<=[.!?])\\s+")
private val wordPattern = Regex("[\\p{L}\\p{Mn}]+")

private val archaicWords = setOf(
    "shall",
    "hath",
    "thee",
    "thou",
    "ye",
    "laconick",
    "doth",
    "thine",
    "wherefore",
    "whence",
    "whilst",
    "unto",
)

private const val MIN_LENGTH = 18
private const val MAX_LENGTH = 135
private const val TARGET_LENGTH = 70
private const val COMMA_PENALTY = 15
private const val ARCHAIC_PENALTY = 40
private const val STEM_MAX_LENGTH = 5

/**
 * Picks at most one simple, straightforward example sentence from Wiktionary examples for [term],
 * rejecting dialogue, lyrics, truncated quotes, fragments, citations, and bloated passages.
 */
fun pickSimpleExample(examples: List<String>, term: String): String? {
    val cleanTerm = normalizeLetters(term)
    if (cleanTerm.isEmpty()) return null
    val stem = cleanTerm.take(minOf(cleanTerm.length, STEM_MAX_LENGTH))
    val isMultiWord = term.trim().any(Char::isWhitespace)

    return examples.asSequence()
        .map(String::trim)
        .filter(::isCleanPassage)
        .flatMap(sentenceSplit::splitToSequence)
        .map(String::trim)
        .filter { isCleanSentence(it, stem, isMultiWord) }
        .minByOrNull(::score)
}

private fun normalizeLetters(text: String): String {
    val normalized = if (text.all { it.code < 128 }) text else Normalizer.normalize(text, Normalizer.Form.NFD)
    return buildString(normalized.length) {
        for (ch in normalized) {
            if (ch.isLetter()) append(ch.lowercaseChar())
        }
    }
}

private fun isCleanPassage(raw: String): Boolean {
    if (raw.isEmpty()) return false
    if (raw[0] == '"' || raw[0] == '“') return false
    if (" / " in raw || "..." in raw) return false
    var quotes = 0
    for (ch in raw) {
        when (ch) {
            '[', ']', '…', '—' -> return false
            '"', '“', '”' -> if (++quotes >= 2) return false
        }
    }
    return true
}

private fun isCleanSentence(sentence: String, stem: String, isMultiWord: Boolean): Boolean {
    if (sentence.length !in MIN_LENGTH..MAX_LENGTH) return false
    if (!sentence[0].isUpperCase()) return false
    if (!isSentenceEnd(sentence[sentence.lastIndex])) return false
    for (ch in sentence) {
        if (isForbiddenSentenceChar(ch)) return false
    }
    return containsStem(sentence, stem, isMultiWord)
}

private fun isSentenceEnd(ch: Char): Boolean = ch == '.' || ch == '!' || ch == '?'

private fun isForbiddenSentenceChar(ch: Char): Boolean = when (ch) {
    '(', ')', ';', ':', '"', '“', '”' -> true
    else -> false
}

private fun containsStem(sentence: String, stem: String, isMultiWord: Boolean): Boolean {
    var i = 0
    val len = sentence.length
    while (i < len) {
        while (i < len && sentence[i].isWhitespace()) i++
        val start = i
        while (i < len && !sentence[i].isWhitespace()) i++
        if (start < i && tokenMatchesStem(sentence, start, i, stem)) return true
    }
    return isMultiWord && normalizeLetters(sentence).contains(stem)
}

private fun tokenMatchesStem(sentence: String, start: Int, end: Int, stem: String): Boolean {
    val token = sentence.substring(start, end)
    if (normalizeLetters(token).startsWith(stem)) return true
    // Only split sub-words when punctuation divides letters inside the token (e.g. hyphenated forms).
    var seenLetter = false
    var seenBreakAfterLetter = false
    for (ch in token) {
        if (ch.isLetter() || Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) {
            if (seenBreakAfterLetter) {
                return wordPattern.findAll(token).any { normalizeLetters(it.value).startsWith(stem) }
            }
            seenLetter = true
        } else if (seenLetter) {
            seenBreakAfterLetter = true
        }
    }
    return false
}

private fun score(sentence: String): Int =
    abs(sentence.length - TARGET_LENGTH) +
        (sentence.count { it == ',' } * COMMA_PENALTY) +
        (if (hasArchaicWord(sentence)) ARCHAIC_PENALTY else 0)

private fun hasArchaicWord(sentence: String): Boolean =
    wordPattern.findAll(sentence).any { it.value.lowercase(Locale.ROOT) in archaicWords }
