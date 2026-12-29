package io.github.rohandroid14.gloss.widget

import android.content.Context
import androidx.core.content.edit
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.DailyPick
import io.github.rohandroid14.gloss.domain.DailyWord
import io.github.rohandroid14.gloss.domain.localDate
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Remembers which word was shown on which day, so every widget shows the same one. */
class DailyWords(context: Context) {
    private val prefs = context.getSharedPreferences("daily-word", Context.MODE_PRIVATE)

    /** The word for [today], or null when the library has none to show. */
    fun wordFor(today: LocalDate, words: List<Word>): Word? = synchronized(lock) {
        val before = history()
        val after = DailyWord.choose(before, words, today)
        if (after != before) save(after)
        after.find { it.day == today }?.let { pick -> words.find { it.id == pick.wordId } }
    }

    /** Chooses a different word for [today] and remembers it, or null when the library has none to show. */
    fun pickNewWord(today: LocalDate, words: List<Word>, random: Random = Random.Default): Word? = synchronized(lock) {
        val before = history()
        val after = DailyWord.pickAnother(before, words, today, random)
        if (after != before) save(after)
        after.find { it.day == today }?.let { pick -> words.find { it.id == pick.wordId } }
    }

    private fun save(picks: List<DailyPick>) {
        prefs.edit { putString(KEY, picks.joinToString(",") { "${it.day.toEpochDay()}:${it.wordId}" }) }
    }

    private fun history(): List<DailyPick> {
        val raw = prefs.getString(KEY, null)
        if (raw.isNullOrEmpty()) return emptyList()
        return raw.split(',').mapNotNull { pick ->
            val sep = pick.indexOf(':')
            if (sep <= 0 || sep == pick.lastIndex || pick.indexOf(':', sep + 1) != -1) return@mapNotNull null
            val day = pick.substring(0, sep).toLongOrNull() ?: return@mapNotNull null
            val id = pick.substring(sep + 1).toLongOrNull() ?: return@mapNotNull null
            DailyPick(LocalDate.ofEpochDay(day), id)
        }
    }

    private companion object {
        const val KEY = "history"
        val lock = Any()
    }
}

suspend fun GlossApp.wordOfTheDay(zone: ZoneId = ZoneId.systemDefault()): Word? {
    val all = words.all.first()
    val today = localDate(words.now(), zone)
    return withContext(Dispatchers.IO) { DailyWords(this@wordOfTheDay).wordFor(today, all) }
}

suspend fun GlossApp.newWordOfTheDay(zone: ZoneId = ZoneId.systemDefault()): Word? {
    val all = words.all.first()
    val today = localDate(words.now(), zone)
    val picked = withContext(Dispatchers.IO) { DailyWords(this@newWordOfTheDay).pickNewWord(today, all) }
    WidgetRefresh.refresh(this)
    return picked
}
