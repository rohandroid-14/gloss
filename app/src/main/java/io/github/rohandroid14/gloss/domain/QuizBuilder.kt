package io.github.rohandroid14.gloss.domain

import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import kotlin.random.Random
import kotlinx.coroutines.CancellationException

enum class QuestionKind { MEANING_OF_WORD, WORD_FOR_MEANING, FILL_THE_BLANK }

data class QuizQuestion(
    val wordId: Long,
    val kind: QuestionKind,
    /** The word, its meaning, or a sentence with [BLANK] in it. */
    val prompt: String,
    val options: List<String>,
    /** Index of the only right option. */
    val answer: Int,
    /** What to show in place of [prompt] once answered: the reader's whole sentence. */
    val solved: String = prompt,
) {
    fun shuffled(random: Random): QuizQuestion {
        val order = options.shuffled(random)
        return copy(options = order, answer = order.indexOf(options[answer]))
    }
}

/** Makes quiz questions from saved words. Wrong options come from the reader's own words first. */
class QuizBuilder(private val dictionary: Dictionary, private val random: Random = Random.Default) {

    suspend fun build(words: List<Word>, now: Long, limit: Int = QUESTIONS): List<QuizQuestion> {
        val ready = words.filter { it.canBeAsked }
        val own = ready.map(::OwnWord)
        val asked = QuestionKind.entries.associateWithTo(mutableMapOf()) { 0 }
        val questions = mutableListOf<QuizQuestion>()
        for (word in inOrder(ready, now)) {
            if (questions.size >= limit) break
            // The kind used least so far, so that a quiz mixes all three.
            val kinds = QuestionKind.entries.shuffled(random).sortedBy { asked.getValue(it) }
            var question: QuizQuestion? = null
            for (kind in kinds) {
                val made = question(word, kind, own) ?: continue
                if (made.options.size > (question?.options?.size ?: 0)) question = made
                if (made.options.size > WRONG_OPTIONS) break
            }
            if (question == null) continue
            asked[question.kind] = asked.getValue(question.kind) + 1
            questions += question
        }
        return questions
    }

    /** Due words first, the longest waiting at the front; then the weakest of the others. */
    private fun inOrder(words: List<Word>, now: Long): List<Word> {
        val (due, others) = words.shuffled(random).partition { it.isDue(now) }
        return due.sortedBy { it.schedule.dueAt } +
            others.sortedWith(compareBy({ it.schedule.intervalDays }, { it.schedule.ease }, { -it.schedule.lapses }))
    }

    private suspend fun question(word: Word, kind: QuestionKind, own: List<OwnWord>): QuizQuestion? {
        val target = own.first { it.id == word.id }.word
        val solved: String
        val prompt: String
        when (kind) {
            QuestionKind.MEANING_OF_WORD -> {
                if (target.meaningNamesItself) return null
                prompt = word.term
                solved = prompt
            }
            QuestionKind.WORD_FOR_MEANING -> {
                prompt = mask(target.meaning, word.term)
                if (prompt != target.meaning && contentWords(prompt).size < 2) return null
                solved = prompt
            }
            QuestionKind.FILL_THE_BLANK -> {
                val sentences = (word.examples + word.note)
                    .mapNotNull { text -> blankOut(text, word.term, target.partOfSpeech)?.let { text to it } }
                val (whole, blanked) = sentences.randomOrNull(random) ?: return null
                prompt = blanked
                solved = whole
            }
        }
        val asMeanings = kind == QuestionKind.MEANING_OF_WORD
        val wrong = wrongOptions(target, asMeanings, own.filter { it.id != word.id }.map { it.word }, tokens(prompt))
        if (wrong.isEmpty()) return null
        val right = target.option(asMeanings)
        val options = (wrong + right).shuffled(random)
        return QuizQuestion(word.id, kind, prompt, options, options.indexOf(right), solved)
    }

    private suspend fun wrongOptions(
        target: QuizWord,
        asMeanings: Boolean,
        own: List<QuizWord>,
        prompt: List<String>,
    ): List<String> {
        val chosen = mutableListOf<QuizWord>()
        val texts = mutableSetOf(target.option(asMeanings).lowercase())
        fun offer(candidate: QuizWord) {
            if (chosen.size == WRONG_OPTIONS || candidate.partOfSpeech != target.partOfSpeech) return
            // A meaning that names its own word shows that it belongs to another word.
            if (asMeanings && candidate.meaningNamesItself) return
            if (!asMeanings && mentions(prompt, candidate.parts)) return
            if (candidate.tooCloseTo(target)) return
            if (texts.add(candidate.option(asMeanings).lowercase())) chosen += candidate
        }
        own.shuffled(random).forEach(::offer)
        val tried = mutableSetOf(target.key)
        tried += chosen.map { it.key }
        repeat(DICTIONARY_ATTEMPTS) {
            if (chosen.size == WRONG_OPTIONS) return@repeat
            val matches = randomWords(target.partOfSpeech, tried)
            tried += matches.map { dictionaryKey(it.word) }
            matches.mapNotNull { it.asQuizWord(target.partOfSpeech) }.forEach(::offer)
        }
        return chosen.map { it.option(asMeanings) }
    }

    /** A dictionary that cannot be read costs some options, not the whole quiz. */
    private suspend fun randomWords(partOfSpeech: String, excluding: Set<String>): List<Match> = try {
        // More than needed, because some will be too close to the answer.
        dictionary.random(partOfSpeech, WRONG_OPTIONS * 3, excluding)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private class OwnWord(word: Word) {
        val id = word.id
        val word = QuizWord(word.term, word.meaning, word.entry?.partOfSpeech.orEmpty(), word.entries)
    }

    companion object {
        const val QUESTIONS = 10
        private const val WRONG_OPTIONS = 3
        private const val DICTIONARY_ATTEMPTS = 3
    }
}

/** Words still waiting for a definition have nothing to ask about. */
val Word.canBeAsked: Boolean get() = !definitionPending && meaning.isNotBlank()

/** A word prepared for comparing with others. */
internal class QuizWord(val term: String, meaning: String, val partOfSpeech: String, entries: List<DictionaryEntry>) {
    val key = dictionaryKey(term)
    val meaning = tidy(meaning)
    val parts = tellingParts(term)
    val meaningNamesItself by lazy { mentions(tokens(this.meaning), parts) }

    /** Every meaning counts, not just the chosen one, because any of them could make an option right. */
    private val meanings = (entries.flatMap { it.senses }.map { it.gloss } + meaning).distinct()
    private val meaningTokens by lazy { meanings.flatMapTo(mutableSetOf(), ::tokens) }
    private val meaningWords by lazy { meanings.map(::contentWords).filter { it.isNotEmpty() }.distinct() }
    private val synonyms by lazy {
        entries.flatMap { entry -> entry.synonyms + entry.senses.flatMap { it.synonyms } }.mapTo(mutableSetOf(), ::dictionaryKey)
    }

    fun option(asMeaning: Boolean) = if (asMeaning) meaning else term

    /** True when both could be right, or when one gives the other away. */
    fun tooCloseTo(other: QuizWord): Boolean =
        key == other.key ||
            key in other.synonyms || other.key in synonyms || synonyms.any { it in other.synonyms } ||
            mentions(parts, other.parts) || mentions(other.parts, parts) ||
            mentions(meaningTokens, other.parts) || mentions(other.meaningTokens, parts) ||
            meaningWords.any { mine -> other.meaningWords.any { overlap(mine, it) >= 0.6 } }

    private fun overlap(a: Set<String>, b: Set<String>) = a.count { it in b }.toDouble() / minOf(a.size, b.size)
}

private val unsuitableTags =
    setOf("obsolete", "archaic", "vulgar", "offensive", "slur", "derogatory", "form-of", "alt-of", "misspelling")
private val formOfAnotherWord = Regex(
    "^(alternative|obsolete|archaic|dated|plural|past|present|simple|comparative|superlative|misspelling|synonym|" +
        "initialism|abbreviation|acronym|clipping)\\b.*\\bof\\b.*",
    RegexOption.IGNORE_CASE,
)

private fun Match.asQuizWord(partOfSpeech: String): QuizWord? {
    val entry = entries.find { it.partOfSpeech == partOfSpeech } ?: return null
    val sense = entry.senses.firstOrNull()?.takeIf(::suitable) ?: return null
    return QuizWord(word, sense.gloss, partOfSpeech, entries)
}

private fun suitable(sense: Sense) =
    sense.gloss.isNotBlank() && sense.tags.none { it in unsuitableTags } && !formOfAnotherWord.matches(sense.gloss)

/** One style for all meanings, so the reader's own wording does not stand out among dictionary text. */
private fun tidy(meaning: String) = meaning.trim().removeSuffix(".").replaceFirstChar(Char::uppercaseChar)
