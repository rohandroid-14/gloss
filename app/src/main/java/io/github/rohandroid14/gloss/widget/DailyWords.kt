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

    /** Cycles [today]'s widget pick to the next usable word in [words], wrapping around. */
    fun advance(today: LocalDate, words: List<Word>): Word? = synchronized(lock) {
        val before = history()
        val (after, next) = advanceHistory(before, words, today)
        if (after != before) save(after)
        next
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

private const val REMEMBERED = 400

internal fun advanceHistory(history: List<DailyPick>, words: List<Word>, today: LocalDate): Pair<List<DailyPick>, Word?> {
    val usable = words.filterNot { it.definitionPending }
    if (usable.isEmpty()) return history to null
    if (usable.size == 1) {
        val only = usable[0]
        return replaceToday(history, today, only.id) to only
    }
    val currentList = DailyWord.choose(history, words, today)
    val currentId = currentList.find { it.day == today }?.wordId
    val currentIndex = usable.indexOfFirst { it.id == currentId }
    val nextIndex = if (currentIndex == -1) 0 else (currentIndex + 1) % usable.size
    val next = usable[nextIndex]
    return replaceToday(currentList, today, next.id) to next
}

private fun replaceToday(history: List<DailyPick>, today: LocalDate, wordId: Long): List<DailyPick> {
    if (history.size <= REMEMBERED && history.any { it.day == today && it.wordId == wordId }) return history
    return (history.filter { it.day != today } + DailyPick(today, wordId))
        .sortedBy { it.day }
        .takeLast(REMEMBERED)
}

suspend fun GlossApp.wordOfTheDay(zone: ZoneId = ZoneId.systemDefault()): Word? {
    val all = words.all.first()
    val today = localDate(words.now(), zone)
    return withContext(Dispatchers.IO) { DailyWords(this@wordOfTheDay).wordFor(today, all) }
}

suspend fun GlossApp.nextWidgetWord(zone: ZoneId = ZoneId.systemDefault()): Word? {
    val all = words.all.first()
    val today = localDate(words.now(), zone)
    return withContext(Dispatchers.IO) { DailyWords(this@nextWidgetWord).advance(today, all) }
}
