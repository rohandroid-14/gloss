package io.github.rohandroid14.gloss.learning

import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.domain.QuestionKind
import io.github.rohandroid14.gloss.domain.QuizBuilder
import io.github.rohandroid14.gloss.domain.QuizQuestion
import io.github.rohandroid14.gloss.domain.QuizWord
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.domain.mentions
import io.github.rohandroid14.gloss.domain.tellingParts
import io.github.rohandroid14.gloss.domain.tokens
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NOW = 1_000_000L
private const val LATER = 2_000_000L

class QuizBuilderTest {
    private val stock = nouns.map { (term, meaning) -> match(term, "noun", meaning) }

    private suspend fun build(words: List<Word>, dictionary: Dictionary = FakeDictionary(), seed: Int = 1) =
        QuizBuilder(dictionary, Random(seed)).build(words, NOW)

    private fun QuizQuestion.right() = options[answer]

    @Test
    fun worksWithASingleWord() = runTest {
        val word = word(1, "laconism", entry("noun", "Extreme brevity in speaking"))
        val question = build(listOf(word), FakeDictionary(stock)).single()
        assertEquals(4, question.options.size)
        assertTrue(question.right() == "laconism" || question.right() == "Extreme brevity in speaking")
    }

    @Test
    fun usesFewerOptionsOrSkipsTheWord() = runTest {
        val word = word(1, "laconism", entry("noun", "Extreme brevity in speaking"))
        assertEquals(2, build(listOf(word), FakeDictionary(stock.take(1))).single().options.size)
        assertTrue(build(listOf(word)).isEmpty())
        // The only other word is of another kind, so it would give itself away.
        assertTrue(build(listOf(word, word(2, "lucid", entry("adjective", "Clear")))).isEmpty())
    }

    @Test
    fun survivesABrokenDictionary() = runTest {
        val broken = object : Dictionary by FakeDictionary() {
            override suspend fun random(partOfSpeech: String, count: Int, excludingKeys: Set<String>): List<Match> =
                error("cannot read")
        }
        val words = nouns.take(4).mapIndexed { i, (term, meaning) -> word(i + 1L, term, entry("noun", meaning)) }
        assertEquals(4, build(words, broken).size)
    }

    @Test
    fun skipsWordsWithoutADefinition() = runTest {
        val words = listOf(word(1, "sonderish", null), word(2, "laconism", entry("noun", "Extreme brevity in speaking")))
        assertEquals(listOf(2L), build(words, FakeDictionary(stock)).map { it.wordId })
        assertTrue(build(emptyList(), FakeDictionary(stock)).isEmpty())
    }

    @Test
    fun asksDueWordsFirstThenTheWeakest() = runTest {
        val words = nouns.mapIndexed { i, (term, meaning) ->
            val id = i + 1L
            val schedule = when (id) {
                5L -> Schedule(dueAt = 50, intervalDays = 60)
                9L -> Schedule(dueAt = 10, intervalDays = 90)
                else -> Schedule(dueAt = LATER, intervalDays = 40 - id.toInt())
            }
            word(id, term, entry("noun", meaning), schedule = schedule)
        }
        assertEquals(listOf(9L, 5L, 12L, 11L, 10L, 8L, 7L, 6L, 4L, 3L), build(words).map { it.wordId })
    }

    @Test
    fun mixesTheThreeKinds() = runTest {
        val words = nouns.mapIndexed { i, (term, meaning) ->
            word(i + 1L, term, entry("noun", meaning), listOf("We spoke about $term all evening"))
        }
        val kinds = build(words).groupingBy { it.kind }.eachCount()
        assertEquals(QuestionKind.entries.toSet(), kinds.keys)
        assertTrue(kinds.values.all { it in 3..4 })
    }

    @Test
    fun blankComesFromTheReadersOwnSentence() = runTest {
        val silent = word(1, "laconism", entry("noun", "Extreme brevity in speaking"), note = "The uncle says little")
        val noted = silent.copy(note = "His laconisms filled the book")
        repeat(30) { seed ->
            val kinds = build(listOf(silent), FakeDictionary(stock), seed).map { it.kind }
            assertFalse(QuestionKind.FILL_THE_BLANK in kinds)
        }
        val question = (0..30).firstNotNullOf { seed ->
            build(listOf(noted), FakeDictionary(stock), seed).single().takeIf { it.kind == QuestionKind.FILL_THE_BLANK }
        }
        assertEquals("His ____ filled the book", question.prompt)
        assertEquals("His laconisms filled the book", question.solved)
        assertEquals("laconism", question.right())
    }

    @Test
    fun neverOffersASecondRightAnswer() = runTest {
        val target = word(1, "halcyon", entry("adjective", "Calm and peaceful", synonyms = listOf("serene")))
        val traps = listOf(
            word(2, "serene", entry("adjective", "Untroubled")),
            word(3, "placid", entry("adjective", "Mild", synonyms = listOf("halcyon"))),
            word(4, "tranquil", entry("adjective", "Unmoving", "Peaceful, calm")),
            word(5, "quiet", entry("adjective", "Silent", synonyms = listOf("serene"))),
            word(6, "halcyonian", entry("adjective", "Of a kingfisher")),
            word(7, "alcyon", entry("adjective", "Alternative form of halcyon")),
        )
        val safe = word(8, "verbose", entry("adjective", "Wordy"))
        repeat(50) { seed ->
            val question = build(listOf(target, safe) + traps, seed = seed).first { it.wordId == 1L }
            assertEquals(2, question.options.size)
            assertTrue(question.options.any { it == "verbose" || it == "Wordy" })
        }
    }

    @Test
    fun meaningThatNamesItsWordIsMaskedOrAvoided() = runTest {
        val word = word(1, "perfidiousness", entry("noun", "The state of being perfidious towards a friend"))
        repeat(30) { seed ->
            val question = build(listOf(word), FakeDictionary(stock.drop(1)), seed).single()
            assertEquals(QuestionKind.WORD_FOR_MEANING, question.kind)
            assertEquals("The state of being ____ towards a friend", question.prompt)
        }
        // Nothing is left to go on, so the word is skipped.
        val hopeless = word(2, "memoranda", entry("noun", "Plural of memorandum"))
        assertTrue(build(listOf(hopeless), FakeDictionary(stock)).isEmpty())
    }

    @Test
    fun everyQuizKeepsTheRules() = runTest {
        // Made-up words and meanings from a small stock, so that clashes are common.
        val syllables = listOf("lan", "tor", "vis", "mel", "quor", "dax", "fen", "rup", "gol", "sith")
        val ideas = listOf(
            "ancient", "bitter", "coastal", "drunken", "elegant", "frozen", "golden", "hollow", "idle", "jagged",
            "keeper", "ladder", "mirror", "needle", "orchard", "pebble", "quarrel", "ribbon", "saddle", "teacup",
        )
        val speech = listOf("noun", "verb", "adjective")
        repeat(400) { seed ->
            val random = Random(seed)
            fun term() = List(random.nextInt(2, 4)) { syllables.random(random) }.joinToString("")
            fun meaning(term: String) = List(random.nextInt(1, 5)) { ideas.random(random) }.joinToString(" ") +
                if (random.nextInt(5) == 0) " ${term}ing" else ""
            fun entry(term: String, partOfSpeech: String) = entry(
                partOfSpeech,
                *Array(random.nextInt(1, 4)) { meaning(term) },
                synonyms = List(random.nextInt(0, 2)) { term() },
            )
            val stock = List(random.nextInt(0, 40)) { term() }.distinct()
                .map { Match(it, listOf(entry(it, speech.random(random)))) }
            val words = List(random.nextInt(0, 25)) { term() }.distinct().mapIndexed { i, term ->
                word(
                    id = i + 1L,
                    term = term,
                    entry = entry(term, speech.random(random)).takeIf { random.nextInt(8) > 0 },
                    examples = if (random.nextBoolean()) listOf("They saw an $term near the ${term}s today") else emptyList(),
                    schedule = Schedule(dueAt = if (random.nextBoolean()) random.nextLong(NOW) else LATER),
                )
            }
            val questions = QuizBuilder(FakeDictionary(stock), random).build(words, NOW)
            check(questions, words, stock)
        }
    }

    private fun check(questions: List<QuizQuestion>, words: List<Word>, stock: List<Match>) {
        assertTrue(questions.size <= QuizBuilder.QUESTIONS)
        assertEquals("each word once", questions.size, questions.map { it.wordId }.distinct().size)
        val asked = questions.map { q -> words.first { it.id == q.wordId } }
        assertEquals("due words first", asked.sortedBy { !it.isDue(NOW) }.map { it.id }, asked.map { it.id })

        val known = words.filter { !it.definitionPending }.map { QuizWord(it.term, it.meaning, it.entry!!.partOfSpeech, it.entries) } +
            stock.map { QuizWord(it.word, it.entries[0].senses[0].gloss, it.entries[0].partOfSpeech, it.entries) }
        questions.zip(asked).forEach { (question, word) ->
            val label = "$question for $word"
            val target = known.first { it.key == word.key }
            assertFalse(label, word.definitionPending)
            assertTrue(label, question.options.size in 2..4)
            assertEquals(label, question.options.size, question.options.map { it.lowercase() }.distinct().size)

            val asMeanings = question.kind == QuestionKind.MEANING_OF_WORD
            assertEquals(label, if (asMeanings) target.meaning else word.term, question.right())
            val parts = tellingParts(word.term)
            if (asMeanings) question.options.forEach { assertFalse(label, mentions(tokens(it), parts)) }
            else assertFalse(label, mentions(tokens(question.prompt), parts))

            question.options.filterIndexed { i, _ -> i != question.answer }.forEach { option ->
                val sources = known.filter { it.partOfSpeech == target.partOfSpeech && it.option(asMeanings) == option }
                assertTrue("$option in $label", sources.any { !it.tooCloseTo(target) && !target.tooCloseTo(it) })
                // Independent of tooCloseTo: no wrong option is a synonym or shares a whole meaning.
                val meanings = word.entries.flatMap { it.senses }.map { it.gloss.lowercase() }
                assertFalse("$option in $label", option.lowercase() in meanings)
                assertFalse("$option in $label", word.entries.any { option in it.synonyms })
            }
        }
    }
}
