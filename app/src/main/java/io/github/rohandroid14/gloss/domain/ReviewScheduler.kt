package io.github.rohandroid14.gloss.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

enum class Rating { AGAIN, HARD, GOOD, EASY }

enum class LearningState(val label: String) { NEW("New"), LEARNING("Learning"), MEMORIZED("Memorized") }

/** When a word should come back. New words are due as soon as they are added. */
@Serializable
data class Schedule(
    val dueAt: Long,
    /** Current gap in days; 0 until the first successful review. */
    val intervalDays: Int = 0,
    val ease: Double = 2.5,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val lastReviewedAt: Long? = null,
) {
    val state: LearningState
        get() = when {
            lastReviewedAt == null -> LearningState.NEW
            intervalDays >= MEMORIZED_DAYS -> LearningState.MEMORIZED
            else -> LearningState.LEARNING
        }

    /**
     * A review in the future, or a gap longer than any rating gives, means the phone's clock was wrong at the time.
     * Such a word counts as due, or it would stay hidden until that date.
     */
    fun isDue(now: Long): Boolean =
        dueAt <= now || dueAt - now > (ReviewScheduler.MAX_DAYS + 1) * DAY || (lastReviewedAt ?: now) - now > DAY

    companion object {
        const val MEMORIZED_DAYS = 21
        private const val DAY = 86_400_000L
    }
}

/**
 * SM-2 style spacing. Gaps are whole days in the user's own calendar, and a word is due from the first moment
 * of its day. Only a forgotten word comes back sooner, after [AGAIN_MINUTES].
 */
object ReviewScheduler {
    const val AGAIN_MINUTES = 10L
    const val MIN_EASE = 1.3

    /** The longest gap any rating gives, in days. */
    const val MAX_DAYS = 365

    /** However well a word was once known, forgetting it brings it back within two weeks. */
    private const val MAX_DAYS_AFTER_LAPSE = 14

    fun next(schedule: Schedule, rating: Rating, now: Long, zone: ZoneId = ZoneId.systemDefault()): Schedule {
        val gap = schedule.intervalDays.coerceAtLeast(0)
        // Zero repetitions means the word is new or was forgotten last time.
        val remembered = schedule.repetitions > 0
        if (rating == Rating.AGAIN) {
            return schedule.copy(
                dueAt = now + Duration.ofMinutes(AGAIN_MINUTES).toMillis(),
                // Missing it again before it is relearned is the same lapse, so neither gap nor ease drops twice.
                intervalDays = if (remembered) (gap / 4).coerceAtMost(MAX_DAYS_AFTER_LAPSE) else gap,
                ease = (schedule.ease - if (remembered) 0.2 else 0.0).coerceAtLeast(MIN_EASE),
                repetitions = 0,
                lapses = schedule.lapses + 1,
                lastReviewedAt = now,
            )
        }
        val days = when {
            !remembered -> firstGap(gap, rating)
            now < schedule.dueAt -> earlyGap(schedule, gap, rating, now, zone)
            else -> dueGap(schedule, gap, rating, now, zone)
        }
        val easeChange = when (rating) {
            Rating.HARD -> -0.15
            Rating.EASY -> 0.15
            else -> 0.0
        }
        return schedule.copy(
            dueAt = date(now, zone).plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli(),
            intervalDays = days,
            ease = (schedule.ease + easeChange).coerceAtLeast(MIN_EASE),
            repetitions = schedule.repetitions + 1,
            lastReviewedAt = now,
        )
    }

    /** What each rating would do now, worded for its button. */
    fun preview(schedule: Schedule, now: Long, zone: ZoneId = ZoneId.systemDefault()): Map<Rating, String> =
        Rating.entries.associateWith { rating ->
            if (rating == Rating.AGAIN) "$AGAIN_MINUTES min"
            else gapLabel(next(schedule, rating, now, zone).intervalDays)
        }

    /** For a new word, or a forgotten one that kept [gap] days of its old gap. */
    private fun firstGap(gap: Int, rating: Rating): Int = when (rating) {
        Rating.HARD -> maxOf(1, gap)
        Rating.GOOD -> maxOf(4, gap + 1)
        else -> maxOf(9, gap + 2)
    }.coerceAtMost(longest(rating))

    private fun dueGap(schedule: Schedule, gap: Int, rating: Rating, now: Long, zone: ZoneId): Int {
        // Remembering a word after its due date shows it was known for longer. The credit is limited to the gap
        // itself, so one long holiday or a wrong clock cannot push a word away for months.
        val late = daysBetween(schedule.dueAt, now, zone).coerceIn(0, gap)
        val ease = schedule.ease.coerceAtLeast(MIN_EASE)
        val hard = maxOf(1, gap, (gap * 1.2).roundToInt())
        val good = maxOf(hard + 1, ((gap + late / 2.0) * ease).roundToInt())
        val easy = maxOf(good + 1, ((gap + late) * ease * 1.3).roundToInt())
        return when (rating) {
            Rating.HARD -> hard
            Rating.GOOD -> good
            else -> easy
        }.coerceAtMost(longest(rating))
    }

    /** Grows only from the days that really passed, so repeating a word before it is due gains nothing. */
    private fun earlyGap(schedule: Schedule, gap: Int, rating: Rating, now: Long, zone: ZoneId): Int {
        val passed = schedule.lastReviewedAt?.let { daysBetween(it, now, zone) }?.coerceIn(0, gap) ?: 0
        val ease = schedule.ease.coerceAtLeast(MIN_EASE)
        val earned = when (rating) {
            Rating.HARD -> passed * 1.2
            Rating.GOOD -> passed * ease
            else -> passed * ease * 1.3
        }.roundToInt()
        return maxOf(1, gap, earned).coerceAtMost(longest(rating))
    }

    /** One day apart, so the buttons still differ at the upper limit. */
    private fun longest(rating: Rating) = when (rating) {
        Rating.HARD -> MAX_DAYS - 2
        Rating.GOOD -> MAX_DAYS - 1
        else -> MAX_DAYS
    }
}

/** A gap in words: "4 days", "3 weeks", "5 months". */
fun gapLabel(days: Int): String = when {
    days < 21 -> count(days, "day")
    days < 60 -> count((days / 7.0).roundToInt(), "week")
    days < 345 -> count((days / 30.4).roundToInt(), "month")
    else -> count((days / 365.0).roundToInt(), "year")
}

/** When a word is back, to follow "Back" or "Next review": "in 10 min", "tomorrow", "in 4 days". */
fun returnLabel(dueAt: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val wait = Duration.ofMillis(dueAt - now)
    val days = daysBetween(now, dueAt, zone)
    return when {
        wait <= Duration.ZERO -> "now"
        wait <= Duration.ofHours(1) -> "in ${(wait.toMillis() + 59_999) / 60_000} min"
        days <= 0 -> "later today"
        days == 1 -> "tomorrow"
        else -> "in ${gapLabel(days)}"
    }
}

private fun count(number: Int, unit: String) = if (number == 1) "1 $unit" else "$number ${unit}s"

private fun date(time: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

/** Calendar days, so a day of 23 or 25 hours still counts as one. */
private fun daysBetween(from: Long, to: Long, zone: ZoneId): Int =
    ChronoUnit.DAYS.between(date(from, zone), date(to, zone)).coerceIn(-100_000, 100_000).toInt()
