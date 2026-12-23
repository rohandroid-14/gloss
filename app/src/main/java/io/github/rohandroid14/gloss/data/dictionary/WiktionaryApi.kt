package io.github.rohandroid14.gloss.data.dictionary

/** Online fallback. Placeholder; the dictionary work package replaces it. */
class WiktionaryApi : OnlineDictionary {
    override suspend fun lookup(text: String): OnlineResult = OnlineResult.Unavailable
}
