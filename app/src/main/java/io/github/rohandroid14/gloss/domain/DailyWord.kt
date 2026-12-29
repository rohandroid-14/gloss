package io.github.rohandroid14.gloss.domain

import io.github.rohandroid14.gloss.data.db.Word
import java.time.LocalDate
import kotlin.random.Random

/** The word shown on one calendar day. */
data class DailyPick(val day: LocalDate, val wordId: Long)

/**
 * Chooses the word of the day from the reader's own library.
 *
 * Choices are remembered instead of recalculated, so adding, removing or memorizing other words
 * cannot change today's word.
 */
object DailyWord {
    private const val REMEMBERED = 400

    /** Returns [history] with a choice for [today], or without one when no word can be shown. */
    fun choose(history: List<DailyPick>, words: List<Word>, today: LocalDate): List<DailyPick> {
        val usable = words.filterNot { it.definitionPending }
        val current = history.find { it.day == today }
        if (current != null && usable.any { it.id == current.wordId }) return history

        val others = history.filter { it.day != today }
        val lastShown = others.groupBy { it.wordId }.mapValues { (_, picks) -> picks.maxOf { it.day } }
        val previous = others.maxByOrNull { it.day }?.wordId
        val candidates = usable.filter { it.id != previous }.ifEmpty { usable }
            .let { rest -> rest.filter { it.state != LearningState.MEMORIZED }.ifEmpty { rest } }
        val chosen = candidates.minWithOrNull(
            compareBy<Word>({ lastShown[it.id] ?: LocalDate.MIN }, { Random(today.toEpochDay() * 31 + it.id).nextInt() }),
        ) ?: return others
        return (others + DailyPick(today, chosen.id)).sortedBy { it.day }.takeLast(REMEMBERED)
    }

    /** Chooses a different usable word at random for [today], so the reader can switch as often as they like. */
    fun pickAnother(
        history: List<DailyPick>,
        words: List<Word>,
        today: LocalDate,
        random: Random = Random.Default,
    ): List<DailyPick> {
        val usable = words.filterNot { it.definitionPending }
        val others = history.filter { it.day != today }
        if (usable.isEmpty()) return others
        val currentId = history.find { it.day == today }?.wordId
        val candidates = usable.filter { it.id != currentId }.ifEmpty { usable }
        val chosen = candidates[random.nextInt(candidates.size)]
        return (others + DailyPick(today, chosen.id)).sortedBy { it.day }.takeLast(REMEMBERED)
    }
}
