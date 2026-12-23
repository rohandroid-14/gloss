package io.github.rohandroid14.gloss.domain

import kotlin.random.Random

/** Progress through one quiz. Words answered wrong the first time are asked once more at the end. */
data class QuizSession(
    val questions: List<QuizQuestion>,
    val index: Int = 0,
    /** Words answered wrong the first time, in order. */
    val missed: List<Long> = emptyList(),
    val planned: Int = questions.size,
) {
    val current: QuizQuestion? get() = questions.getOrNull(index)
    val repeating: Boolean get() = index >= planned
    val right: Int get() = planned - missed.size

    val progress: String
        get() = if (repeating) "Repeat ${index - planned + 1} of ${missed.size}" else "${index + 1} of $planned"

    /** Notes the answer to the current question without moving on. */
    fun answered(correct: Boolean, random: Random): QuizSession {
        val question = current ?: return this
        if (correct || repeating) return this
        return copy(questions = questions + question.shuffled(random), missed = missed + question.wordId)
    }

    fun next() = copy(index = index + 1)
}
