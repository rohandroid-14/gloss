package io.github.rohandroid14.gloss.data.dictionary

/** Queries [fallback] only when [primary] answers [OnlineResult.NotFound]. */
class FallbackOnlineDictionary(
    private val primary: OnlineDictionary,
    private val fallback: OnlineDictionary,
) : OnlineDictionary {
    override suspend fun lookup(text: String): OnlineResult = when (val result = primary.lookup(text)) {
        OnlineResult.NotFound -> fallback.lookup(text)
        is OnlineResult.Found, OnlineResult.Unavailable -> result
    }
}
