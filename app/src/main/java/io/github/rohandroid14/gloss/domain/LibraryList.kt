package io.github.rohandroid14.gloss.domain

import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.Serializable

/** [inText] is the label inside a sentence. */
enum class LibrarySort(val label: String, val inText: String) {
    NEWEST("Newest", "newest"), A_TO_Z("A to Z", "A to Z"), DUE_SOONEST("Due soonest", "due soonest")
}

@Serializable
data class LibraryQuery(
    val text: String = "",
    val sort: LibrarySort = LibrarySort.NEWEST,
    val state: LearningState? = null,
    val source: String? = null,
) {
    val narrows: Boolean get() = text.isNotBlank() || state != null || source != null
}

/** The words that fit [query], in its order. Expects the list newest first; words found by name come before the rest. */
fun List<Word>.matching(query: LibraryQuery): List<Word> {
    val text = plain(query.text)
    val found = filter { word ->
        (query.state == null || word.state == query.state) &&
            (query.source == null || plain(word.sourceTitle) == plain(query.source)) &&
            (text.isEmpty() || word.searched().any { text in plain(it) })
    }
    val sorted = when (query.sort) {
        LibrarySort.NEWEST -> found
        LibrarySort.A_TO_Z -> found.map { plain(it.term) to it }.sortedBy { it.first }.map { it.second }
        LibrarySort.DUE_SOONEST -> found.sortedWith(compareBy({ it.definitionPending }, { it.schedule.dueAt }))
    }
    if (text.isEmpty()) return sorted
    return sorted.sortedBy { word ->
        val term = plain(word.term)
        if (term.startsWith(text)) 0 else if (text in term) 1 else 2
    }
}

private fun Word.searched() = listOf(term, meaning, note, sourceTitle)

data class Source(val title: String, val type: SourceType)

/** Every source once, the latest used first. Expects words newest first. */
fun sourcesOf(words: List<Word>): List<Source> = words
    .filter { it.sourceTitle.isNotBlank() }
    .distinctBy { plain(it.sourceTitle) }
    .map { Source(it.sourceTitle, it.sourceType) }

private val accents = Regex("\\p{M}+")

/** Ignores case, accents and outer spaces, so "resume" finds "résumé". */
private fun plain(text: String): String {
    val lower = text.trim().lowercase(Locale.ROOT).replace('’', '\'')
    return if (lower.all { it.code < 128 }) lower else Normalizer.normalize(lower, Normalizer.Form.NFD).replace(accents, "")
}
