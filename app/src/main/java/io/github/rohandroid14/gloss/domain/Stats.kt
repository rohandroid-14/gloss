package io.github.rohandroid14.gloss.domain

import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters.previousOrSame

/** The time scales of the "words added" chart. [bars] counts the current day, week or month too. */
enum class Span(val label: String, val bars: Int) { DAYS("Days", 7), WEEKS("Weeks", 8), MONTHS("Months", 12) }

/** Words added from [from] up to, but not including, [until]. */
data class Added(val from: LocalDate, val until: LocalDate, val count: Int)

data class SourceCount(val title: String, val type: SourceType, val count: Int)

/** Everything the tracker shows. Days are calendar days in the reader's current time zone. */
data class Stats(
    val today: LocalDate,
    val total: Int,
    val streak: Int,
    val added: Map<Span, List<Added>>,
    val memorized: Int,
    val learning: Int,
    val new: Int,
    val reviewsThisWeek: Int,
    /** Oldest week first, seven days each. The current week includes days still to come. */
    val heatmap: List<List<Added>>,
    val topSources: List<SourceCount>,
    /** Most frequent first. Null counts the words saved without a source. */
    val types: List<Pair<SourceType?, Int>>,
)

fun stats(words: List<Word>, reviews: List<Review>, now: Long, zone: ZoneId, firstDay: DayOfWeek): Stats {
    val today = localDate(now, zone)
    val perDay = words.groupingBy { localDate(it.addedAt, zone) }.eachCount()
    val states = words.groupingBy { it.state }.eachCount()
    val weekStart = today.with(previousOrSame(firstDay))
    return Stats(
        today = today,
        total = words.size,
        streak = streak(perDay.keys, today),
        added = Span.entries.associateWith { added(perDay, it, today, firstDay) },
        memorized = states[LearningState.MEMORIZED] ?: 0,
        learning = states[LearningState.LEARNING] ?: 0,
        new = states[LearningState.NEW] ?: 0,
        reviewsThisWeek = reviews.count { localDate(it.reviewedAt, zone) in weekStart..weekStart.plusDays(6) },
        heatmap = (HEATMAP_WEEKS - 1 downTo 0L).map { week(perDay, weekStart.minusWeeks(it)) },
        topSources = topSources(words),
        types = words.groupingBy { word -> word.sourceType.takeIf { word.hasSource } }.eachCount().toList()
            .sortedWith(compareBy({ it.first == null }, { -it.second }, { it.first })),
    )
}

fun localDate(time: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

/** The first moment of the next calendar day, which is not always 24 hours after the last one. */
fun nextMidnight(now: Long, zone: ZoneId): Long =
    localDate(now, zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

/** Consecutive days with at least one added word. A day that has only just begun does not end a streak. */
fun streak(days: Set<LocalDate>, today: LocalDate): Int {
    val last = if (today in days) today else today.minusDays(1)
    return generateSequence(last) { it.minusDays(1) }.takeWhile { it in days }.count()
}

/** How dark a day is drawn: 0 for no words, 1 for one, 2 for two or three, 3 for more. */
fun heatLevel(count: Int): Int = when {
    count <= 0 -> 0
    count == 1 -> 1
    count <= 3 -> 2
    else -> 3
}

private const val HEATMAP_WEEKS = 12L
private const val TOP_SOURCES = 5

private fun added(perDay: Map<LocalDate, Int>, span: Span, today: LocalDate, firstDay: DayOfWeek): List<Added> {
    val weekStart = today.with(previousOrSame(firstDay))
    val back = span.bars - 1L
    return when (span) {
        Span.DAYS -> week(perDay, weekStart)
        Span.WEEKS -> (back downTo 0).map { range(perDay, weekStart.minusWeeks(it), weekStart.minusWeeks(it - 1)) }
        Span.MONTHS -> today.withDayOfMonth(1).let { month ->
            (back downTo 0).map { range(perDay, month.minusMonths(it), month.minusMonths(it - 1)) }
        }
    }
}

private fun week(perDay: Map<LocalDate, Int>, start: LocalDate) =
    (0L..6L).map { range(perDay, start.plusDays(it), start.plusDays(it + 1)) }

private fun range(perDay: Map<LocalDate, Int>, from: LocalDate, until: LocalDate) =
    Added(from, until, generateSequence(from) { it.plusDays(1) }.takeWhile { it < until }.sumOf { perDay[it] ?: 0 })

/** An untitled book is what a card looks like when the source was simply left blank. */
private val Word.hasSource get() = sourceTitle.isNotBlank() || sourceType != SourceType.BOOK

/** The same title typed with other capitals is one source; the latest spelling is shown. */
private fun topSources(words: List<Word>) = words
    .filter { it.sourceTitle.isNotBlank() }
    .groupBy { it.sourceTitle.trim().lowercase() to it.sourceType }
    .map { (key, group) -> SourceCount(group.maxBy { it.addedAt }.sourceTitle.trim(), key.second, group.size) }
    .sortedWith(compareBy({ -it.count }, { it.title.lowercase() }))
    .take(TOP_SOURCES)
