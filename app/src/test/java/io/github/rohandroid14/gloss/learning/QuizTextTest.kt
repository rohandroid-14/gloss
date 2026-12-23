package io.github.rohandroid14.gloss.learning

import io.github.rohandroid14.gloss.domain.blankOut
import io.github.rohandroid14.gloss.domain.givesAway
import io.github.rohandroid14.gloss.domain.mask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizTextTest {
    @Test
    fun blanksInflectedForms() {
        val cases = listOf(
            Triple("susurrus", "noun", "The susurruses of the leaves" to "The ____ of the leaves"),
            Triple("obfuscate", "verb", "He obfuscated the plain truth" to "He ____ the plain truth"),
            Triple("obfuscate", "verb", "Stop obfuscating the plain truth" to "Stop ____ the plain truth"),
            Triple("perfidy", "noun", "Their perfidies were many" to "Their ____ were many"),
            Triple("vilify", "verb", "The press vilified him daily" to "The press ____ him daily"),
            Triple("abet", "verb", "She was abetting a crime" to "She was ____ a crime"),
            Triple("lucid", "adjective", "The lucidest account so far" to "The ____ account so far"),
            Triple("beg the question", "verb", "That begged the question again, sadly" to "That ____ again, sadly"),
            Triple("red herring", "noun", "Both were red herrings after all" to "Both were ____ after all"),
            Triple("ne'er-do-well", "noun", "Two ne’er-do-wells sat there" to "Two ____ sat there"),
        )
        cases.forEach { (term, partOfSpeech, sentences) ->
            assertEquals(term, sentences.second, blankOut(sentences.first, term, partOfSpeech))
        }
    }

    @Test
    fun blanksEveryTraceOfTheWord() {
        assertEquals(
            "His ____ reply, given ____, was ____.",
            blankOut("His Laconic reply, given laconically, was laconic.", "laconic", "adjective"),
        )
        assertEquals("What a/an ____ day it was", blankOut("What an ephemeral day it was", "ephemeral", "adjective"))
        assertEquals("the ____’s long sound", blankOut("the susurrus’s long sound", "susurrus", "noun"))
    }

    @Test
    fun leavesOtherSentencesAlone() {
        assertNull(blankOut("The uncle who answers with one word", "laconic", "adjective"))
        assertNull(blankOut("The carpet was red and old", "car", "noun"))
        assertNull(blankOut("", "car", "noun"))
        assertNull("nothing to go on", blankOut("Laconic!", "laconic", "adjective"))
    }

    @Test
    fun knowsWordFamilies() {
        assertTrue(givesAway("obfuscation", "obfuscate"))
        assertTrue(givesAway("perfidious", "perfidy"))
        assertTrue(givesAway("fathomable", "unfathomable"))
        assertTrue(givesAway("sadly", "sad"))
        assertFalse(givesAway("carpet", "car"))
        assertFalse(givesAway("content", "contain"))
        assertEquals("The quality of being ____", mask("The quality of being perfidious", "perfidy"))
        assertEquals("____ or simple", mask("Naive or simple", "naïve"))
    }
}
