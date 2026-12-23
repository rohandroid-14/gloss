package io.github.rohandroid14.gloss.data.dictionary

import java.util.Locale
import java.util.zip.InflaterInputStream
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One part of speech of a word. The short names match tools/build_dictionary.py. */
@Serializable
data class DictionaryEntry(
    @SerialName("p") val partOfSpeech: String = "",
    @SerialName("i") val ipa: List<String> = emptyList(),
    @SerialName("e") val etymology: String = "",
    @SerialName("s") val senses: List<Sense> = emptyList(),
    @SerialName("y") val synonyms: List<String> = emptyList(),
)

@Serializable
data class Sense(
    @SerialName("g") val gloss: String,
    @SerialName("t") val tags: List<String> = emptyList(),
    @SerialName("x") val examples: List<String> = emptyList(),
)

private val json = Json { ignoreUnknownKeys = true }
private val spaces = Regex("\\s+")
private val edgePunctuation = Regex("^[\\s\"“”.,;:!?()]+|[\\s\"“”.,;:!?()]+$")

/** The form used to match typed or spoken text with dictionary headwords. */
fun dictionaryKey(text: String): String =
    text.replace('’', '\'').replace(edgePunctuation, "").replace(spaces, " ").lowercase(Locale.ROOT)

fun decodeEntry(partOfSpeech: String, compressed: ByteArray): DictionaryEntry {
    val text = InflaterInputStream(compressed.inputStream()).bufferedReader().use { it.readText() }
    return json.decodeFromString<DictionaryEntry>(text).copy(partOfSpeech = partOfSpeechName(partOfSpeech))
}

private fun partOfSpeechName(code: String) = when (code) {
    "adj" -> "adjective"
    "adv" -> "adverb"
    "intj" -> "interjection"
    "prep" -> "preposition"
    "conj" -> "conjunction"
    "pron" -> "pronoun"
    "det" -> "determiner"
    "num" -> "number"
    "prep_phrase", "adv_phrase" -> "phrase"
    else -> code
}
