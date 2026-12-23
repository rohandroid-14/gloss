package io.github.rohandroid14.gloss.data.dictionary

import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Inflater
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

/** Typed or spoken text as a word: without outer punctuation and extra spaces. */
fun cleanWord(text: String): String = text.replace('’', '\'').replace(edgePunctuation, "").replace(spaces, " ")

/** The form used to match typed or spoken text with dictionary headwords. */
fun dictionaryKey(text: String): String = cleanWord(text).lowercase(Locale.ROOT)

/** Reads the entries of one headword. [preset] is the text the build script compressed them against. */
fun decodeEntries(compressed: ByteArray, preset: ByteArray): List<DictionaryEntry> =
    json.decodeFromString<List<DictionaryEntry>>(inflate(compressed, preset).decodeToString())
        .map { it.copy(partOfSpeech = partOfSpeechName(it.partOfSpeech)) }

internal fun inflate(compressed: ByteArray, preset: ByteArray? = null): ByteArray {
    val inflater = Inflater(true)
    try {
        if (preset != null) inflater.setDictionary(preset)
        // Some zlib versions need one more byte after raw data to notice its end.
        inflater.setInput(compressed.copyOf(compressed.size + 1))
        val out = ByteArrayOutputStream(compressed.size * 4)
        val buffer = ByteArray(8192)
        while (!inflater.finished()) {
            val count = inflater.inflate(buffer)
            check(count > 0 || inflater.finished()) { "Damaged dictionary entry" }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    } finally {
        inflater.end()
    }
}

/** Codes used by Wiktionary data and the names shown for them. */
private val partOfSpeechNames = mapOf(
    "adj" to "adjective",
    "adv" to "adverb",
    "intj" to "interjection",
    "prep" to "preposition",
    "conj" to "conjunction",
    "pron" to "pronoun",
    "det" to "determiner",
    "num" to "number",
    "prep_phrase" to "phrase",
    "adv_phrase" to "phrase",
    "postp" to "postposition",
)

internal fun partOfSpeechName(code: String) = partOfSpeechNames[code] ?: code

internal fun partOfSpeechCodes(name: String) = partOfSpeechNames.filterValues { it == name }.keys + name
