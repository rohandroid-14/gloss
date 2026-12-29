package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.domain.pickSimpleExample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleTextTest {
    @Test
    fun rejectsDilettanteDialogue() {
        val dialogue = listOf(
            "\"I thought you weren't into all this occult stuff, Zack.\" \"I'm a dilettante,\" Zack Ransom replied. \"I dabble.\"",
            "“You’re just a dilettante,” said Zack Ransom, shaking his head.",
        )
        assertNull(pickSimpleExample(dialogue, "dilettante"))
    }

    @Test
    fun picksSimpleLaconicSentenceOverArchaicBloatedQuote() {
        val examples = listOf(
            "I grow laconick even beyond laconicism; for sometimes I return only yes, or no, to questionary or petitionary epistles of half a yard long.",
            "His sense was strong and his style laconic.",
        )
        assertEquals(
            "His sense was strong and his style laconic.",
            pickSimpleExample(examples, "laconic"),
        )
    }

    @Test
    fun picksOneSimpleNostrumSentenceAndRejectsTruncatedFragment() {
        val first = "Many nostrums and traditional medicaments are mentioned throughout Greek literature as aphrodisiac stimulants."
        val second = "After each day's work in the fields, Brown was given some nostrum and made to repeat the ordeal."
        val truncated = "reformers of church charities [...made] known […]..."

        val picked = pickSimpleExample(listOf(truncated, first, second), "nostrum")
        assertTrue(picked == first || picked == second)

        assertNull(pickSimpleExample(listOf(truncated), "nostrum"))
    }

    @Test
    fun picksCleanDoppelgangerSentenceOverLyrics() {
        val clean = "The uncanniness provoked by doppelgangers is particularly acute because the thing that becomes unfamiliar is you."
        val lyrics = "She is my doppelganger / Walking through the neon night / A shadow in the mirror."
        assertEquals(clean, pickSimpleExample(listOf(lyrics, clean), "doppelganger"))
        assertEquals(clean, pickSimpleExample(listOf(lyrics, clean), "doppelgänger"))
    }

    @Test
    fun rejectsHalcyonParentheticalAndPoetry() {
        val examples = listOf(
            "The halcyon (or kingfisher) was said by the ancients to calm the winter seas.",
            "While the halcyon broods upon the tranquil wave / And winter storms are hushed to sleep.",
        )
        assertNull(pickSimpleExample(examples, "halcyon"))
    }

    @Test
    fun splitsPetrichorMultiSentenceAndPicksCleanMatchingSentence() {
        val passage = "The sources of the heavenly scent during and immediately after it rains are petrichor and geosmin. " +
            "Petricor is an oil produced by plants then absorbed by rocks and soil and released into the air during rainfall."
        assertEquals(
            "The sources of the heavenly scent during and immediately after it rains are petrichor and geosmin.",
            pickSimpleExample(listOf(passage), "petrichor"),
        )
    }

    @Test
    fun returnsNullForBlankOrEmptyInputs() {
        assertNull(pickSimpleExample(emptyList(), "laconic"))
        assertNull(pickSimpleExample(listOf("", "   "), "laconic"))
        assertNull(pickSimpleExample(listOf("His sense was strong and his style laconic."), ""))
        assertNull(pickSimpleExample(listOf("His sense was strong and his style laconic."), "   "))
        assertNull(pickSimpleExample(listOf("His sense was strong and his style laconic."), "12345"))
    }

    @Test
    fun prefersModernSimplerSentenceAndRejectsInvalidPunctuationOrShape() {
        val archaic = "Thou shalt find his brief laconic reply quite pleasing to the ear."
        val commaHeavy = "Quietly, calmly, and without hesitation, he gave a laconic answer."
        val modern = "She gave a laconic answer that surprised everyone in the room."

        assertEquals(modern, pickSimpleExample(listOf(archaic, commaHeavy, modern), "laconic"))

        val rejected = listOf(
            "A laconic reply.",
            "This intentionally bloated laconic sentence runs on and on far past the maximum character limit so that it should always be rejected as too long.",
            "lowercase start with laconic word at the end.",
            "Missing ending punctuation on this laconic sentence",
            "He offered a laconic reply — the room fell silent.",
            "Note: his laconic reply ended the meeting quickly.",
            "The weather stayed pleasant throughout the entire afternoon.",
        )
        assertNull(pickSimpleExample(rejected, "laconic"))
    }

    @Test
    fun handlesMultiWordTermsWithoutFalseArchaicPenalties() {
        val withModernYes = "Yes, their offer was a bona fide commitment to help everyone involved."
        val archaic = "Unto them we offered a bona fide pledge of lasting peace and friendship."
        assertEquals(withModernYes, pickSimpleExample(listOf(archaic, withModernYes), "bona fide"))
    }
}
