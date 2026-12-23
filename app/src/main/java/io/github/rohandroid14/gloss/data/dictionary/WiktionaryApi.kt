package io.github.rohandroid14.gloss.data.dictionary

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Online fallback: current Wiktionary entries from freedictionaryapi.com (no key, 1,000 requests an hour).
 * The service has no etymologies. It answers unknown words with an empty list, not with an error status.
 */
class WiktionaryApi(
    /** Returns the response body for a URL, or throws IOException when there is no usable answer. */
    private val fetch: (String) -> String = ::download,
) : OnlineDictionary {
    private val requests = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Returns at once when cancelled. A request that is under way cannot be stopped, so it ends by itself, unheard. */
    override suspend fun lookup(text: String): OnlineResult {
        val answer = requests.async { ask(text) }
        try {
            return answer.await()
        } finally {
            answer.cancel()
        }
    }

    private fun CoroutineScope.ask(text: String): OnlineResult {
        val word = cleanWord(text)
        return try {
            // The service tells upper and lower case apart, and knows names only with a capital: Sisyphus.
            val lower = word.lowercase(Locale.ROOT)
            val answer = listOf(word, lower, lower.replaceFirstChar { it.titlecase(Locale.ROOT) }).filter { it.isNotEmpty() }.distinct()
                .firstNotNullOfOrNull { spelling ->
                    ensureActive()
                    request(spelling).takeIf { it.known }
                }
            val match = answer?.match ?: answer?.formOf?.let { request(it).match }
            if (match != null) OnlineResult.Found(match) else OnlineResult.NotFound
        } catch (_: IOException) {
            OnlineResult.Unavailable
        } catch (_: SerializationException) {
            // For example the sign-in page of a public network.
            OnlineResult.Unavailable
        }
    }

    private fun request(word: String): WiktionaryAnswer {
        val path = URLEncoder.encode(word, "UTF-8").replace("+", "%20")
        return parseWiktionary(fetch("https://freedictionaryapi.com/api/v1/entries/en/$path"))
    }
}

private fun download(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 10_000
        // The default names the phone model and Android version.
        connection.setRequestProperty("User-Agent", "Gloss")
        connection.setRequestProperty("Accept", "application/json")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

/** [match] is null when the word is unknown or only a form of another word, [formOf]. */
internal class WiktionaryAnswer(val known: Boolean, val match: Match?, val formOf: String?)

private val json = Json { ignoreUnknownKeys = true }
private val ipa = Regex("/[^/]+/")
private val label = Regex("^\\(([^)]*)\\)\\s*")
private val crossReference = Regex(
    "^(?:.*\\b(?:form|spelling|misspelling|plural|participle|past|tense|singular|comparative|superlative)) of ([^.,:;(“]+)\\.?.*$",
    RegexOption.IGNORE_CASE,
)

internal fun parseWiktionary(body: String): WiktionaryAnswer {
    val answer = json.decodeFromString<Answer>(body)
    val english = answer.entries.filter { it.language.code == "en" }
    var formOf: String? = null
    val entries = english.mapNotNull { entry ->
        val senses = entry.senses.flatMap { it.flatten() }.mapNotNull { sense ->
            val target = crossReference.find(sense.definition)?.groupValues?.get(1)?.trim()
            if (target != null && ("form of" in sense.tags || "alt of" in sense.tags || "standard spelling of" in sense.definition)) {
                if (formOf == null) formOf = target
                null
            } else {
                sense.toSense(answer.word)
            }
        }
        if (senses.isEmpty()) return@mapNotNull null
        DictionaryEntry(
            partOfSpeech = partOfSpeechName(entry.partOfSpeech),
            ipa = entry.pronunciations.filter { it.type == "ipa" && ipa.matches(it.text) }.map { it.text }.distinct().take(2),
            senses = senses.take(10),
            synonyms = entry.synonyms.distinct().filter { it != answer.word }.take(6),
        )
    }
    return WiktionaryAnswer(
        known = english.isNotEmpty(),
        match = if (entries.isEmpty()) null else Match(answer.word, entries),
        formOf = formOf.takeIf { it != answer.word },
    )
}

@Serializable
private class Answer(val word: String, val entries: List<Entry>)

@Serializable
private class Entry(
    val language: Language,
    val partOfSpeech: String,
    val pronunciations: List<Pronunciation> = emptyList(),
    val senses: List<ApiSense> = emptyList(),
    val synonyms: List<String> = emptyList(),
)

@Serializable
private class Language(val code: String)

@Serializable
private class Pronunciation(val type: String, val text: String)

@Serializable
private class Quote(val text: String)

@Serializable
private class ApiSense(
    val definition: String,
    val tags: List<String> = emptyList(),
    val examples: List<String> = emptyList(),
    val quotes: List<Quote> = emptyList(),
    val synonyms: List<String> = emptyList(),
    val subsenses: List<ApiSense> = emptyList(),
) {
    fun flatten(): List<ApiSense> = listOf(this) + subsenses.flatMap { it.flatten() }

    fun toSense(word: String): Sense? {
        // Labels are repeated in brackets before the definition.
        val prefix = label.find(definition)?.takeIf { match -> tags.any { it in match.groupValues[1] } }
        val gloss = definition.removePrefix(prefix?.value.orEmpty()).trim()
        if (gloss.none(Char::isLetter)) return null
        return Sense(
            gloss = gloss,
            tags = tags.filter { it !in uninteresting }.take(4),
            examples = (examples + quotes.map { it.text }).filter { it.length in 3..220 }.take(2),
            synonyms = synonyms.distinct().filter { it != word }.take(6),
        )
    }
}

private val uninteresting = setOf("countable", "uncountable", "not comparable", "comparable", "usually", "often", "also")
