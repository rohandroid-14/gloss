package io.github.rohandroid14.gloss.domain

import io.github.rohandroid14.gloss.data.db.Word
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val date = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

private fun day(time: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

fun isSameDay(a: Long, b: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean = day(a, zone) == day(b, zone)

fun addedText(word: Word, now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    when (ChronoUnit.DAYS.between(day(word.addedAt, zone), day(now, zone))) {
        0L -> "Added today"
        1L -> "Added yesterday"
        else -> "Added ${day(word.addedAt, zone).format(date)}"
    }

/** When the word comes back, for example "Next review in 4 days". */
fun nextReviewText(word: Word, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    if (word.definitionPending) return "Reviews start once it has a meaning"
    if (word.isDue(now)) return "Ready to review"
    return when (val days = ChronoUnit.DAYS.between(day(now, zone), day(word.schedule.dueAt, zone))) {
        0L -> "Next review later today"
        1L -> "Next review tomorrow"
        in 2L..30L -> "Next review in $days days"
        else -> "Next review ${day(word.schedule.dueAt, zone).format(date)}"
    }
}

/** Grammar labels that say nothing about how a word is used. */
private val grammar = setOf(
    "countable", "uncountable", "not-comparable", "comparable", "transitive", "intransitive", "ambitransitive",
    "attributive", "predicative", "reflexive", "usually", "sometimes", "often", "also",
)

/** Labels worth showing beside a meaning, such as "obsolete" or "literary". */
fun usageOf(tags: List<String>): String =
    tags.filter { it !in grammar }.joinToString(", ") { it.replace('-', ' ') }
