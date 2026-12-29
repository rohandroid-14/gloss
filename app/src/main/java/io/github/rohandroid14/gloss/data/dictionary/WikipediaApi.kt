package io.github.rohandroid14.gloss.data.dictionary

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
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
 * Online fallback using the English Wikipedia REST summary endpoint.
 * Used for loanwords, cultural terms, and proper nouns absent from Wiktionary.
 */
class WikipediaApi(
    /** Returns the response body for a URL, null for HTTP 404, or throws IOException on failure. */
    private val fetch: (String) -> String? = ::download,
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
        if (word.isEmpty()) return OnlineResult.NotFound
        val titled = word.replaceFirstChar { it.titlecase(Locale.ROOT) }
        val candidates = listOf(word, titled, word.replace(' ', '_'), titled.replace(' ', '_'))
            .filter { it.isNotEmpty() }
            .distinct()

        return try {
            for (candidate in candidates) {
                ensureActive()
                val encoded = URLEncoder.encode(candidate, "UTF-8").replace("+", "%20")
                val body = fetch("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded") ?: continue
                return parseWikipediaSummary(body, word)
            }
            OnlineResult.NotFound
        } catch (_: IOException) {
            OnlineResult.Unavailable
        } catch (_: SerializationException) {
            OnlineResult.Unavailable
        }
    }
}

private fun download(url: String): String? {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "Gloss/1.1 (https://github.com/rohandroid-14/gloss)")
        connection.setRequestProperty("Accept", "application/json")
        val code = connection.responseCode
        if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
        if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private const val MAX_SUMMARY_LENGTH = 260
private val json = Json { ignoreUnknownKeys = true }
private val sentenceBoundary = Regex("(?<=[.!?])\\s+")
private val whitespace = Regex("\\s+")
private val combiningMarks = Regex("\\p{M}+")

/** Compares titles without diacritics so "deja vu" matches Wikipedia's "Déjà vu". */
private fun foldDiacritics(text: String): String =
    Normalizer.normalize(dictionaryKey(text), Normalizer.Form.NFD).replace(combiningMarks, "")

internal fun parseWikipediaSummary(body: String, queriedWord: String): OnlineResult {
    val page = json.decodeFromString<WikipediaSummary>(body)
    if (page.type != "standard" || page.extract.isBlank()) return OnlineResult.NotFound

    val cleanTitle = page.title.substringBefore(" (").trim().ifEmpty { queriedWord }
    if (foldDiacritics(cleanTitle) != foldDiacritics(queriedWord)) return OnlineResult.NotFound

    val summary = condenseExtract(page.extract)
    if (summary.isEmpty()) return OnlineResult.NotFound

    return OnlineResult.Found(
        Match(
            word = cleanTitle,
            entries = listOf(
                DictionaryEntry(
                    partOfSpeech = "From Wikipedia",
                    senses = listOf(Sense(gloss = summary)),
                ),
            ),
        ),
    )
}

private fun condenseExtract(extract: String): String {
    val clean = extract.trim().replace(whitespace, " ")
    if (clean.isEmpty()) return ""

    val sentences = clean.split(sentenceBoundary).filter { it.isNotBlank() }
    if (sentences.isEmpty()) return ""

    val first = sentences[0]
    if (first.length > MAX_SUMMARY_LENGTH) {
        val cut = first.lastIndexOf(' ', startIndex = MAX_SUMMARY_LENGTH - 1)
        var end = if (cut > 0) cut else MAX_SUMMARY_LENGTH - 1
        if (end > 0 && Character.isHighSurrogate(first[end - 1])) end--
        return "${first.substring(0, end)}…"
    }

    if (sentences.size >= 2) {
        val combined = "$first ${sentences[1]}"
        if (combined.length <= MAX_SUMMARY_LENGTH) return combined
    }
    return first
}

@Serializable
private class WikipediaSummary(
    val type: String,
    val title: String,
    val description: String = "",
    val extract: String = "",
)
