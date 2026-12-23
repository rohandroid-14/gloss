package io.github.rohandroid14.gloss.ui.edit

import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Source
import kotlinx.serialization.Serializable

/** A text field of [WordForm] that can be typed in or dictated to. */
sealed interface FormField {
    data object SourceTitle : FormField
    data object Note : FormField
    data class Example(val index: Int) : FormField
}

/** What the reader writes about a word, while adding or editing it. */
@Serializable
data class WordForm(
    val sourceTitle: String = "",
    val sourceType: SourceType = SourceType.BOOK,
    val note: String = "",
    val examples: List<String> = emptyList(),
) {
    val hasText: Boolean get() = sourceTitle.isNotBlank() || note.isNotBlank() || examples.any(String::isNotBlank)

    operator fun get(field: FormField): String = when (field) {
        FormField.SourceTitle -> sourceTitle
        FormField.Note -> note
        is FormField.Example -> examples.getOrElse(field.index) { "" }
    }

    fun with(field: FormField, text: String): WordForm = when (field) {
        FormField.SourceTitle -> copy(sourceTitle = text)
        FormField.Note -> copy(note = text)
        is FormField.Example -> copy(examples = examples.mapIndexed { i, old -> if (i == field.index) text else old })
    }

    fun withSource(source: Source) = copy(sourceTitle = source.title, sourceType = source.type)

    /** Adds dictated text after what is already there, so speaking never wipes typed words. */
    fun withSpoken(field: FormField, spoken: String): WordForm {
        val old = this[field].trimEnd()
        val new = spoken.trim()
        if (new.isEmpty()) return this
        return with(field, if (old.isEmpty()) new.replaceFirstChar(Char::uppercase) else "$old $new")
    }

    fun withExample() = copy(examples = examples + "")

    fun withoutExample(index: Int) = copy(examples = examples.filterIndexed { i, _ -> i != index })

    /** The same content as it is stored, for spotting real changes. */
    fun tidy() = copy(
        sourceTitle = sourceTitle.trim(),
        note = note.trim(),
        examples = examples.map(String::trim).filter(String::isNotEmpty),
    )

    companion object {
        fun of(word: Word) = WordForm(word.sourceTitle, word.sourceType, word.note, word.examples)
    }
}
