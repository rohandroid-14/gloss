package io.github.rohandroid14.gloss.domain

/** Progress through one round of flashcards. Words rated Again go to the back of [queue]. */
data class ReviewSession(
    val queue: List<Long>,
    val total: Int = queue.size,
    /** Words rated at least once. */
    val rated: Set<Long> = emptySet(),
    /** Words rated Again at least once. */
    val missed: Set<Long> = emptySet(),
) {
    val current: Long? get() = queue.firstOrNull()
    val repeating: Boolean get() = current in rated

    val progress: String
        get() = if (repeating) "Repeat, ${queue.size} left" else "${rated.size + 1} of $total"

    fun rated(rating: Rating): ReviewSession {
        val id = current ?: return this
        val again = rating == Rating.AGAIN
        return copy(
            queue = if (again) queue.drop(1) + id else queue.drop(1),
            rated = rated + id,
            missed = if (again) missed + id else missed,
        )
    }

    /** Leaves out a word that was deleted meanwhile. */
    fun dropped(): ReviewSession {
        val id = current ?: return this
        return copy(queue = queue.drop(1), total = if (id in rated) total else total - 1)
    }
}
