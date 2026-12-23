package io.github.rohandroid14.gloss.domain

import java.util.Locale

/**
 * Turns letters said one by one into a word: "L A C O N I C", "ell ay see", "double s", "L as in lemon".
 * Speech recognizers write the same sounds in many ways, so there can be several readings, best first.
 */
fun spelledWords(spoken: String): List<String> {
    val tokens = tokensOf(spoken)
    if (tokens.isEmpty()) return emptyList()
    val readings = buildList {
        // "laconic, L A C O N I C": the letters after the word say it again.
        val whole = tokens.first()
        val rest = tokens.drop(1)
        if (whole.length > 1 && rest.size >= 2) {
            read(rest).takeIf { it == whole }?.let(::add)
        }
        add(read(tokens))
        add(read(tokens, doubleU = "uu"))
        // For recognizers that glue letters into words: "H and some".
        add(read(tokens, literal = true))
    }
    return readings.map(String::trim).filter { word -> word.any(Char::isLetter) }.distinct()
}

/** True when ordinary dictation was clearly a spelling, so no special mode is needed. */
fun looksSpelled(spoken: String): Boolean {
    val tokens = tokensOf(spoken)
    return tokens.count { it.length == 1 && it[0].isLetter() } >= 3 && tokens.all { it.length == 1 || it in repeats }
}

private val separators = Regex("[^\\p{L}\\p{N}']+")

private fun tokensOf(spoken: String): List<String> =
    spoken.replace('’', '\'').lowercase(Locale.ROOT).split(separators).map { it.trim('\'') }.filter(String::isNotEmpty)

private fun read(tokens: List<String>, doubleU: String = "w", literal: Boolean = false): String {
    val word = StringBuilder()
    var i = 0
    var times = 1
    while (i < tokens.size) {
        val token = tokens[i]
        val next = tokens.getOrNull(i + 1)
        if (token == "double" && next in uNames) {
            word.append(doubleU)
            i += 2
            continue
        }
        if (token in repeats && next != null) {
            times = repeats.getValue(token)
            i++
            continue
        }
        val letter = letterOf(token, literal)
        val example = if (letter != null) exampleAfter(tokens, i) else null
        when {
            example != null -> {
                word.append(clearer(letter!!, example.word).repeat(times))
                i = example.end
            }
            letter != null -> {
                word.append(letter.repeat(times))
                i++
                if (letter == "x" && tokens.getOrNull(i) == "ray") i++
            }
            else -> {
                if (literal || token !in fillers) {
                    // A run of letters the recognizer joined up; "double" belongs to its first letter.
                    if (token.all { it.isLetter() || it == '\'' }) word.append(token.take(1).repeat(times)).append(token.drop(1))
                }
                i++
            }
        }
        times = 1
    }
    return word.toString()
}

private class Example(val word: String, val end: Int)

/** The word in "L as in lemon", "L for lemon" or "L like lemon", if one follows the letter at [index]. */
private fun exampleAfter(tokens: List<String>, index: Int): Example? {
    val link = tokens.getOrNull(index + 1) ?: return null
    val at = when {
        link == "as" && tokens.getOrNull(index + 2) in setOf("in", "an") -> index + 3
        link in setOf("for", "four", "4", "like", "as") -> index + 2
        else -> return null
    }
    // Listening may stop before the example word; the link itself is never part of the spelling.
    return Example(tokens.getOrNull(at).orEmpty(), at + 1)
}

/** M and N, or B and P, sound alike, so the example word is trusted over the letter. "X as in extra" stays X. */
private fun clearer(letter: String, example: String): String = when {
    letter == "x" && example.startsWith("ex") -> letter
    example.firstOrNull()?.isLetter() == true -> example.take(1)
    else -> letter
}

private fun letterOf(token: String, literal: Boolean): String? = when {
    token.length == 1 && token[0].isLetter() -> token
    literal -> null
    else -> names[token]
}

private val repeats = mapOf("double" to 2, "triple" to 3)
private val uNames = setOf("u", "you", "yew", "ew")
private val fillers = setOf(
    "and", "then", "next", "comma", "um", "uh", "er", "capital", "small", "letter", "the", "it's", "its", "is", "spelled",
    "spelt", "word", "stop",
)

private val names: Map<String, String> = buildMap {
    fun letter(letter: String, vararg spoken: String) = spoken.forEach { put(it, letter) }
    letter("a", "ay", "eh", "hey", "alpha", "alfa")
    letter("b", "bee", "be", "bravo")
    letter("c", "see", "sea", "cee", "si", "charlie")
    letter("d", "dee", "delta")
    letter("e", "ee", "echo")
    letter("f", "ef", "eff", "foxtrot")
    letter("g", "gee", "jee", "golf")
    letter("h", "aitch", "haitch", "hotel")
    letter("i", "eye", "aye", "india")
    letter("j", "jay", "juliet", "juliett")
    letter("k", "kay", "okay", "kilo")
    letter("l", "el", "ell", "elle", "lima")
    letter("m", "em", "mike")
    letter("n", "en", "november")
    letter("o", "oh", "owe", "oscar")
    letter("p", "pee", "pea", "papa")
    letter("q", "cue", "queue", "kew", "quebec")
    letter("r", "ar", "are", "our", "romeo")
    letter("s", "es", "ess", "sierra")
    letter("t", "tee", "tea", "tango")
    letter("u", "you", "yew", "uniform")
    letter("v", "vee", "we", "victor")
    letter("w", "whiskey", "whisky")
    letter("x", "ex", "xray")
    letter("y", "why", "wye", "yankee")
    letter("z", "zee", "zed", "said", "zulu")
    letter("-", "hyphen", "dash")
    letter("'", "apostrophe")
    letter(" ", "space")
}
