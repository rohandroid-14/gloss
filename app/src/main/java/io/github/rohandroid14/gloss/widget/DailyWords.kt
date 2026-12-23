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
import kotlinx.coroutines.flow.first

/** Remembers which word was shown on which day, so every widget shows the same one. */
class DailyWords(context: Context) {
    private val prefs = context.getSharedPreferences("daily-word", Context.MODE_PRIVATE)

    /** The word for [today], or null when the library has none to show. */
    fun wordFor(today: LocalDate, words: List<Word>): Word? = synchronized(lock) {
        val before = history()
        val after = DailyWord.choose(before, words, today)
        if (after != before) prefs.edit { putString(KEY, after.joinToString(",") { "${it.day.toEpochDay()}:${it.wordId}" }) }
        after.find { it.day == today }?.let { pick -> words.find { it.id == pick.wordId } }
    }

    private fun history(): List<DailyPick> = prefs.getString(KEY, null).orEmpty().split(',').mapNotNull { pick ->
        val (day, id) = pick.split(':').mapNotNull(String::toLongOrNull).takeIf { it.size == 2 } ?: return@mapNotNull null
        DailyPick(LocalDate.ofEpochDay(day), id)
    }

    private companion object {
        const val KEY = "history"
        val lock = Any()
    }
}

suspend fun GlossApp.wordOfTheDay(zone: ZoneId = ZoneId.systemDefault()): Word? =
    DailyWords(this).wordFor(localDate(words.now(), zone), words.all.first())
