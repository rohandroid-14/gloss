package io.github.rohandroid14.gloss.data.dictionary

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.DefinitionLookup
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Fills in words that were saved without a definition, as soon as there is a connection.
 * A word that nobody knows stays pending and is asked for again after [DefinitionLookup.RECHECK_AFTER].
 */
object PendingDefinitions {
    private const val WORK = "pending-definitions"
    internal const val MAX_ATTEMPTS = 10

    /** Called once when the app process starts. */
    fun start(app: GlossApp) {
        app.scope.launch {
            try {
                app.dictionary.prepare()
            } catch (e: IOException) {
                // The screens show this when they need the dictionary.
                Log.w("Gloss", "Dictionary not ready", e)
            }
        }
        app.scope.launch {
            val unknown = UnknownWords(app)
            var before: Set<String>? = null
            app.words.all.map { words -> words.filter(Word::definitionPending).map(Word::key).toSet() }
                .distinctUntilChanged()
                .collect { pending ->
                    unknown.keepOnly(pending)
                    val new = pending - before.orEmpty()
                    if (DefinitionLookup.due(new, unknown.all(), app.words.now()).isNotEmpty()) {
                        // At app start, leave a waiting retry alone. A new word is worth trying at once.
                        enqueue(app, if (before == null) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE)
                    }
                    before = pending
                }
        }
    }

    private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<PendingDefinitionsWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, request)
    }
}

class PendingDefinitionsWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as GlossApp
        val finished = fillPending(app.words, app.dictionary, app.online, UnknownWords(app))
        // After about a day of failures, wait for the next app start.
        return if (finished || runAttemptCount + 1 >= PendingDefinitions.MAX_ATTEMPTS) Result.success() else Result.retry()
    }
}

/** Returns false when some words should be tried again soon. */
internal suspend fun fillPending(words: WordRepository, offline: Dictionary, online: OnlineDictionary, unknown: UnknownWords): Boolean {
    val pending = words.pending().associateBy(Word::key)
    val due = DefinitionLookup.due(pending.keys, unknown.all(), words.now())
    return DefinitionLookup(
        offline = { key ->
            try {
                offline.lookup(pending.getValue(key).term)
            } catch (_: IOException) {
                null
            }
        },
        online = { key -> online.lookup(pending.getValue(key).term) },
        found = { key, match ->
            val now = words.now()
            words.edit(pending.getValue(key).id) { word ->
                // The reader may have changed or completed the word in the meantime.
                if (!word.definitionPending || word.entries.isNotEmpty() || word.key != key) return@edit word
                word.copy(
                    entries = match.entries,
                    entryIndex = 0,
                    senseIndex = 0,
                    definitionPending = false,
                    schedule = word.schedule.copy(dueAt = now),
                )
            }
        },
        notFound = { key -> unknown.add(key, words.now()) },
    ).run(due)
}

/** When the online dictionary last said that it does not know a word. */
class UnknownWords(context: Context, name: String = "unknown_words") {
    private val stored = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun all(): Map<String, Long> = stored.all.mapNotNull { (key, time) -> (time as? Long)?.let { key to it } }.toMap()

    fun add(key: String, time: Long) = stored.edit { putLong(key, time) }

    fun keepOnly(keys: Set<String>) {
        val gone = stored.all.keys - keys
        if (gone.isNotEmpty()) stored.edit { gone.forEach(::remove) }
    }
}
