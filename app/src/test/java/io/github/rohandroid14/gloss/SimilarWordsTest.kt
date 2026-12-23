package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.Sense
import org.junit.Assert.assertEquals
import org.junit.Test

class SimilarWordsTest {
    private val approval = Sense("Approval.", synonyms = listOf("consent"))
    private val penalty = Sense("A penalty.")

    @Test
    fun belongToTheChosenMeaning() {
        val sanction = DictionaryEntry("noun", senses = listOf(approval, penalty), synonyms = listOf("ratification"))
        assertEquals(listOf("consent"), sanction.synonymsOf(approval))
        assertEquals(emptyList<String>(), sanction.synonymsOf(penalty))
    }

    @Test
    fun allFitAWordWithOneMeaning() {
        val word = DictionaryEntry("noun", senses = listOf(approval), synonyms = listOf("ratification", "consent"))
        assertEquals(listOf("consent", "ratification"), word.synonymsOf(approval))
    }
}
