package io.github.rohandroid14.gloss.ui.flashcards

import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.returnLabel
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/** What the flashcards and quiz tabs say before a session starts. */
data class Overview(
    val words: Int = 0,
    val due: Int = 0,
    /** Words still waiting for a definition; they are never asked. */
    val pending: Int = 0,
    /** When the next word is back, or null when nothing is scheduled. */
    val nextReview: String? = null,
) {
    val ready: Int get() = words - pending
}

fun overview(words: List<Word>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Overview {
    val ready = words.filterNot { it.definitionPending }
    return Overview(
        words = words.size,
        due = ready.count { it.isDue(now) },
        pending = words.size - ready.size,
        nextReview = ready.filterNot { it.isDue(now) }.minOfOrNull { it.schedule.dueAt }
            ?.let { returnLabel(it, now, zone) },
    )
}

/** Keeps up with the clock too, because words become due while the screen is open. */
fun WordRepository.overview(): Flow<Overview> {
    val clock = flow {
        while (true) {
            emit(now())
            delay(10_000)
        }
    }
    return combine(all, clock) { words, now -> overview(words, now) }.distinctUntilChanged()
}
