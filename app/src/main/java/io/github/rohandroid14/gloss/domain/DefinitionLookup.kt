package io.github.rohandroid14.gloss.domain

import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.OnlineResult
import kotlin.time.Duration.Companion.days

/** Decides where to look for missing definitions and when to give up. */
class DefinitionLookup(
    private val offline: suspend (key: String) -> Match?,
    private val online: suspend (key: String) -> OnlineResult,
    private val found: suspend (key: String, Match) -> Unit,
    private val notFound: suspend (key: String) -> Unit,
) {
    /** Returns false when the service could not be reached and [keys] should be tried again soon. */
    suspend fun run(keys: Collection<String>): Boolean {
        var failures = 0
        for (key in keys) {
            val match = offline(key)
            if (match != null) {
                found(key, match)
                continue
            }
            // The service is down; the offline dictionary may still know the remaining words.
            if (failures >= 2) continue
            when (val result = online(key)) {
                is OnlineResult.Found -> found(key, result.match)
                OnlineResult.NotFound -> notFound(key)
                OnlineResult.Unavailable -> failures++
            }
        }
        return failures == 0
    }

    companion object {
        val RECHECK_AFTER = 30.days

        /** The [pending] words to look up now, given when each was last reported unknown. */
        fun due(pending: Collection<String>, unknownSince: Map<String, Long>, now: Long): List<String> =
            pending.filter { key ->
                val checked = unknownSince[key] ?: return@filter true
                // A clock that was set back must not block the word for years.
                now < checked || now - checked >= RECHECK_AFTER.inWholeMilliseconds
            }
    }
}
