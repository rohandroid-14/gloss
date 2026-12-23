package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.SpellingDistance
import io.github.rohandroid14.gloss.data.dictionary.SpellingIndex
import io.github.rohandroid14.gloss.data.dictionary.plainLetters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpellingIndexTest {
    private val words = listOf("run", "color", "laconic", "petrichor", "susurrus", "iconic", "lagoon")
    private val index = SpellingIndex((words.joinToString("\n") + "\ncolour\t2\n").toByteArray())

    private fun closest(text: String, sameSound: Set<Int> = emptySet()) = index.closest(text, sameSound, 3).map { words[it - 1] }

    private fun distance(a: String, b: String) = SpellingDistance(a.toByteArray()).to(b.toByteArray(), 0, b.length, 100)

    @Test
    fun findsMisspelledWords() {
        assertEquals("laconic", closest("lakonic").first())
        assertEquals("susurrus", closest("sussurus").first())
        assertEquals("petrichor", closest("petricore").first())
        assertTrue(closest("zzzzzz").isEmpty())
        assertTrue(closest("").isEmpty())
    }

    @Test
    fun otherSpellingsLeadToTheirHeadword() = assertEquals(listOf("color"), closest("colour"))

    @Test
    fun wordsThatSoundTheSameMayDifferMoreInWriting() {
        assertTrue("susurrus" !in closest("tsoosaroose"))
        assertEquals("susurrus", closest("tsoosaroose", sameSound = setOf(5)).first())
    }

    @Test
    fun slipsByEarCostLess() {
        assertEquals(0, distance("abc", "abc"))
        assertEquals(3, distance("occured", "occurred"))
        assertEquals(3, distance("teh", "the"))
        assertEquals(5, distance("cat", "kat"))
        assertEquals(10, distance("cat", "bat"))
        assertEquals(17, distance("", "ab"))
    }

    @Test
    fun plainLettersDropAccentsAndSeparators() {
        assertEquals("dejavu", plainLetters("déjà vu"))
        assertEquals("neerdowell", plainLetters("ne'er-do-well"))
        assertEquals("aesthetic", plainLetters("æsthetic"))
    }
}
