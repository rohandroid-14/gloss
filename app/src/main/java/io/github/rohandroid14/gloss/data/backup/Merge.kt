package io.github.rohandroid14.gloss.data.backup

import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey

/**
 * Combines a word that is both on this phone and in a backup:
 *  - what is written on the phone stays; only an empty source, note, examples or missing definition is filled in;
 *  - reviews from both sides are kept, each once;
 *  - learning progress comes from the side that was reviewed last, the phone when equal;
 *  - the earlier added date counts, because that is when the word was first met.
 *
 * Merging the same backup again changes nothing.
 */
fun merge(local: SavedWord, backup: SavedWord): SavedWord {
    val here = local.word
    val there = backup.word
    var word = here.copy(addedAt = minOf(here.addedAt, there.addedAt))
    if (here.sourceTitle.isBlank() && there.sourceTitle.isNotBlank()) {
        word = word.copy(sourceTitle = there.sourceTitle, sourceType = there.sourceType)
    }
    if (here.note.isBlank()) word = word.copy(note = there.note)
    if (here.examples.isEmpty()) word = word.copy(examples = there.examples)
    if (here.entries.isEmpty() && there.entries.isNotEmpty()) {
        word = word.copy(
            entries = there.entries,
            entryIndex = there.entryIndex,
            senseIndex = there.senseIndex,
            definitionPending = there.definitionPending,
        )
    }
    if ((there.schedule.lastReviewedAt ?: 0) > (here.schedule.lastReviewedAt ?: 0)) {
        word = word.copy(schedule = there.schedule)
    }
    val known = local.reviews.mapTo(HashSet()) { it.identity }
    val missing = backup.reviews.filter { known.add(it.identity) }.map { it.copy(id = 0, wordId = here.id) }
    return SavedWord(word, local.reviews + missing)
}

/** Like [merge], but also keeps both notes and all sentences, because the reader wrote each of them and asked for [deleted] back. */
fun reunite(added: SavedWord, deleted: SavedWord): SavedWord {
    val merged = merge(added, deleted)
    val notes = listOf(deleted.word.note, added.word.note).filter(String::isNotBlank).distinct()
    return merged.copy(
        word = merged.word.copy(
            note = notes.joinToString("\n"),
            examples = (deleted.word.examples + added.word.examples).distinct(),
        ),
    )
}

private val Review.identity get() = Triple(reviewedAt, rating, kind)

/** What an import does. [updated] is the part of [alreadyHere] that gained something from the backup. */
data class ImportSummary(val added: Int, val alreadyHere: Int, val updated: Int)

/** The result of merging a whole file into the library, not yet stored. */
class ImportPlan(val added: List<SavedWord>, val updated: List<SavedWord>, unchanged: Int) {
    val summary = ImportSummary(added.size, updated.size + unchanged, updated.size)
}

fun planImport(library: List<SavedWord>, file: BackupFile): ImportPlan {
    val before = library.associateBy { it.word.key }
    val after = LinkedHashMap<String, SavedWord>()
    for (saved in file.words) {
        // Keys are worked out again, in case the rules changed since the file was written.
        val fresh = SavedWord(saved.word.copy(id = 0, key = dictionaryKey(saved.word.term)), saved.reviews.map { it.copy(id = 0, wordId = 0) })
        val existing = after[fresh.word.key] ?: before[fresh.word.key]
        after[fresh.word.key] = if (existing == null) fresh else merge(existing, fresh)
    }
    val (known, new) = after.values.partition { it.word.key in before }
    val changed = known.filter { it != before[it.word.key] }
    return ImportPlan(new, changed, known.size - changed.size)
}
