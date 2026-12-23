package io.github.rohandroid14.gloss.domain

import java.time.Duration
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

    companion object {
        const val MEMORIZED_DAYS = 21
    }
}

/** Placeholder rules; the learning work package replaces the body. */
object ReviewScheduler {
    fun next(schedule: Schedule, rating: Rating, now: Long): Schedule {
        val days = if (rating == Rating.AGAIN) 0 else 1
        return schedule.copy(
            dueAt = now + if (days == 0) Duration.ofMinutes(10).toMillis() else Duration.ofDays(1).toMillis(),
            intervalDays = days,
            lastReviewedAt = now,
        )
    }
}
