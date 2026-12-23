package io.github.rohandroid14.gloss.capture

import io.github.rohandroid14.gloss.domain.looksSpelled
import io.github.rohandroid14.gloss.domain.spelledWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpellingTest {
    private fun spells(expected: String, vararg spoken: String) =
        spoken.forEach { assertEquals(it, expected, spelledWords(it).firstOrNull()) }

    @Test
    fun readsPlainLetters() = spells("laconic", "L A C O N I C", "l a c o n i c", "L-A-C-O-N-I-C", "L. A. C. O. N. I. C.", "L, A, C, O, N, I, C")

    @Test
    fun readsLetterNamesAsRecognizersWriteThem() {
        spells("laconic", "ell ay see oh en eye see", "el a sea o n i cee")
        spells("query", "queue you ee are why", "cue u e r wye")
        spells("jazz", "jay ay zed zed", "jay a zee zee")
        spells("the", "tea aitch ee", "tee haitch e")
        spells("fbgkmpstvx", "eff bee gee kay em pee ess tee vee ex")
    }

    @Test
    fun readsRepeatedLetters() {
        spells("miss", "M I double S", "m i double ess")
        spells("bookkeeper", "B double O double K double E P E R")
        spells("zzz", "triple Z")
        spells("llama", "double l a m a")
    }

    @Test
    fun readsExamples() {
        spells("lace", "L as in lemon A C E", "L for lemon, A for apple, C for cat, E for egg", "L like lemon A C E")
        spells("lace", "L 4 lemon A C E")
        spells("miss", "M I double S as in sugar")
    }

    @Test
    fun trustsTheExampleOverASimilarSoundingLetter() {
        spells("nap", "M as in Nancy A B as in papa")
        spells("ax", "A X as in extra")
    }

    @Test
    fun readsTheRadioAlphabet() = spells("fox", "foxtrot oscar x-ray", "Foxtrot Oscar X ray")

    @Test
    fun doubleUIsWOrTwoUs() {
        spells("raw", "R A double U", "r a double you", "R A W")
        assertTrue("vacuum" in spelledWords("V A C double U M"))
    }

    @Test
    fun joinsLettersThatWereGluedTogether() {
        spells("laconic", "LAC ONIC", "L A conic", "LACONIC")
        assertTrue("handsome" in spelledWords("H and some"))
    }

    @Test
    fun ignoresWordsAroundTheLetters() {
        spells("cat", "C and A and then T", "the word is spelled C A T", "capital C A T")
        spells("laconic", "laconic L A C O N I C")
    }

    @Test
    fun keepsMarksInsideWords() {
        spells("ne'er-do", "N E apostrophe E R hyphen D O")
        spells("ad hoc", "A D space H O C")
    }

    @Test
    fun givesNothingForNoLetters() {
        assertEquals(emptyList<String>(), spelledWords(""))
        assertEquals(emptyList<String>(), spelledWords(" ... "))
        assertEquals(emptyList<String>(), spelledWords("7 8"))
    }

    @Test
    fun survivesUnfinishedPhrases() {
        spells("l", "L as in", "L as")
        spelledWords("double")
        spelledWords("double u")
        spelledWords("L for")
    }

    @Test
    fun tellsSpellingFromSpeech() {
        assertTrue(looksSpelled("L A C O N I C"))
        assertTrue(looksSpelled("m i double s"))
        assertFalse(looksSpelled("laconic"))
        assertFalse(looksSpelled("a b"))
        assertFalse(looksSpelled("as a rule I go"))
    }
}
