package io.github.rohandroid14.gloss.domain

import java.util.Locale

private class Phoneme(val ipa: String, val respelling: String, val isVowel: Boolean)

private val phonemes: List<Phoneme> = listOf(
    // Diphthongs and long vowels
    Phoneme("eɪ", "ay", true),
    Phoneme("aɪ", "eye", true),
    Phoneme("aʊ", "ow", true),
    Phoneme("ɔɪ", "oy", true),
    Phoneme("oʊ", "oh", true),
    Phoneme("əʊ", "oh", true),
    Phoneme("iː", "ee", true),
    Phoneme("uː", "oo", true),
    Phoneme("ɔː", "aw", true),
    Phoneme("ɑː", "ah", true),
    Phoneme("ɜː", "ur", true),
    Phoneme("ɪə", "eer", true),
    Phoneme("eə", "air", true),
    Phoneme("ɛə", "air", true),
    Phoneme("ʊə", "oor", true),
    // Single vowels
    Phoneme("ɒ", "aw", true),
    Phoneme("ɔ", "aw", true),
    Phoneme("ɑ", "ah", true),
    Phoneme("ɝ", "ur", true),
    Phoneme("ɜ", "ur", true),
    Phoneme("ɚ", "er", true),
    Phoneme("æ", "a", true),
    Phoneme("ɛ", "eh", true),
    Phoneme("e", "eh", true),
    Phoneme("ɪ", "ih", true),
    Phoneme("ᵻ", "ih", true),
    Phoneme("ɨ", "ih", true),
    Phoneme("ʊ", "uu", true),
    Phoneme("ʉ", "oo", true),
    Phoneme("ʌ", "uh", true),
    Phoneme("ə", "uh", true),
    Phoneme("ɐ", "uh", true),
    Phoneme("ɵ", "oh", true),
    Phoneme("i", "ee", true),
    Phoneme("u", "oo", true),
    Phoneme("a", "ah", true),
    Phoneme("o", "oh", true),
    // Syllabic consonants
    Phoneme("n\u0329", "uhn", true),
    Phoneme("l\u0329", "uhl", true),
    Phoneme("m\u0329", "uhm", true),
    Phoneme("ɹ\u0329", "er", true),
    Phoneme("r\u0329", "er", true),
    // Affricates and multi-char consonants
    Phoneme("t\u0361ʃ", "ch", false),
    Phoneme("t\u035Cʃ", "ch", false),
    Phoneme("tʃ", "ch", false),
    Phoneme("d\u0361ʒ", "j", false),
    Phoneme("d\u035Cʒ", "j", false),
    Phoneme("dʒ", "j", false),
    Phoneme("t\u0361s", "ts", false),
    Phoneme("t\u035Cs", "ts", false),
    Phoneme("ts", "ts", false),
    // Single IPA consonants
    Phoneme("ʃ", "sh", false),
    Phoneme("ʒ", "zh", false),
    Phoneme("θ", "th", false),
    Phoneme("ð", "dh", false),
    Phoneme("ŋ", "ng", false),
    Phoneme("ɹ", "r", false),
    Phoneme("r", "r", false),
    Phoneme("ɫ", "l", false),
    Phoneme("j", "y", false),
    Phoneme("ɡ", "g", false),
    Phoneme("ɾ", "t", false),
    Phoneme("ʔ", "", false),
    // Standard ASCII consonants
    Phoneme("p", "p", false),
    Phoneme("b", "b", false),
    Phoneme("t", "t", false),
    Phoneme("d", "d", false),
    Phoneme("k", "k", false),
    Phoneme("g", "g", false),
    Phoneme("f", "f", false),
    Phoneme("v", "v", false),
    Phoneme("s", "s", false),
    Phoneme("z", "z", false),
    Phoneme("h", "h", false),
    Phoneme("m", "m", false),
    Phoneme("n", "n", false),
    Phoneme("l", "l", false),
    Phoneme("w", "w", false),
).sortedByDescending { it.ipa.length }

private val whitespace = Regex("\\s+")
private val sShiftOnset = Regex("^(?:t[ɹr]|p[ɹrl]|k[ɹrl]|[ptk](?![ʃ͡s]))")

/**
 * Converts an English IPA transcription (e.g. "/ˈnɒs.tɹəm/") into a readable phonetic respelling
 * with primary-stressed syllables in ALL CAPS (e.g. "NAW-struhm"), or null for empty or non-phonetic input.
 */
fun ipaToRespelling(ipa: String): String? {
    val stripped = ipa.trim()
        .removeSurrounding("/", "/")
        .removeSurrounding("[", "]")
        .trim()
    if (stripped.isEmpty() || stripped.any(Char::isDigit)) return null

    val words = stripped.split(whitespace).mapNotNull(::convertWord)
    if (words.isEmpty()) return null
    return words.joinToString(" ").takeIf { text -> text.any(Char::isLetter) }
}

private class Syllable(val stress: Char?, val phonemes: List<Phoneme>) {
    fun endsWithS(): Boolean = phonemes.size > 1 && phonemes.last().ipa == "s" && phonemes.dropLast(1).any(Phoneme::isVowel)
    fun rawOnset(): String = phonemes.joinToString("") { it.ipa }
}

private fun convertWord(word: String): String? {
    val normalized = word.replace('ˑ', 'ː')
    val hasDots = '.' in normalized
    val rawParts = splitRawSyllables(normalized)
    if (rawParts.isEmpty()) return null

    val syllables = mutableListOf<Syllable>()
    for (part in rawParts) {
        val stress = part.firstOrNull()?.takeIf { it == 'ˈ' || it == 'ˌ' }
        val body = if (stress != null) part.drop(1) else part
        val units = tokenize(body)
        if (units.isEmpty()) continue
        if (!hasDots && units.count(Phoneme::isVowel) > 1) {
            val split = splitUndotted(units)
            split.forEachIndexed { index, group ->
                syllables += Syllable(if (index == 0) stress else null, group)
            }
        } else {
            syllables += Syllable(stress, units)
        }
    }
    if (syllables.isEmpty()) return null

    val shifted = shiftTrailingS(syllables)
    val rendered = shifted.mapNotNull { syllable ->
        val text = syllable.phonemes.joinToString("") { it.respelling }
        if (text.none(Char::isLetter)) return@mapNotNull null
        if (syllable.stress == 'ˈ') text.uppercase(Locale.ROOT) else text.lowercase(Locale.ROOT)
    }
    return rendered.takeIf { it.isNotEmpty() }?.joinToString("-")
}

/** Splits on syllable dots and before primary/secondary stress marks when not at the start. */
private fun splitRawSyllables(word: String): List<String> {
    val parts = mutableListOf<String>()
    val current = StringBuilder()
    for (ch in word) {
        when (ch) {
            '.' -> {
                if (current.isNotEmpty()) parts += current.toString()
                current.clear()
            }
            'ˈ', 'ˌ' -> {
                if (current.isNotEmpty()) parts += current.toString()
                current.clear()
                current.append(ch)
            }
            else -> current.append(ch)
        }
    }
    if (current.isNotEmpty()) parts += current.toString()
    return parts
}

private fun tokenize(text: String): List<Phoneme> {
    val lowered = text.lowercase(Locale.ROOT)
    val result = mutableListOf<Phoneme>()
    var i = 0
    while (i < lowered.length) {
        val match = phonemes.firstOrNull { lowered.startsWith(it.ipa, startIndex = i) }
        if (match != null) {
            result += match
            i += match.ipa.length
        } else {
            // Skip tie bars, length marks, diacritics, and unrecognized symbols.
            i++
        }
    }
    return result
}

/** Splits an undotted syllable with multiple vowels before single intervocalic consonants (or after the first of a cluster). */
private fun splitUndotted(units: List<Phoneme>): List<List<Phoneme>> {
    val vowelIndices = units.indices.filter { units[it].isVowel }
    if (vowelIndices.size < 2) return listOf(units)

    val cutPoints = mutableListOf<Int>()
    for (idx in 0 until vowelIndices.lastIndex) {
        val currentVowel = vowelIndices[idx]
        val nextVowel = vowelIndices[idx + 1]
        val consonantsBetween = nextVowel - currentVowel - 1
        cutPoints += when (consonantsBetween) {
            0 -> nextVowel
            1 -> nextVowel - 1
            else -> currentVowel + 2
        }
    }

    val groups = mutableListOf<List<Phoneme>>()
    var start = 0
    for (cut in cutPoints) {
        groups += units.subList(start, cut)
        start = cut
    }
    groups += units.subList(start, units.size)
    return groups
}

/** Moves a trailing /s/ into the next syllable's onset when it precedes a stop (e.g. /ˈnɒs.tɹəm/ -> /ˈnɒ.stɹəm/). */
private fun shiftTrailingS(syllables: List<Syllable>): List<Syllable> {
    val result = syllables.toMutableList()
    for (i in 0 until result.lastIndex) {
        val current = result[i]
        val next = result[i + 1]
        if (current.endsWithS() && next.stress == null && sShiftOnset.containsMatchIn(next.rawOnset())) {
            val s = current.phonemes.last()
            result[i] = Syllable(current.stress, current.phonemes.dropLast(1))
            result[i + 1] = Syllable(next.stress, listOf(s) + next.phonemes)
        }
    }
    return result
}
