package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.DictionaryEntry
import io.github.rohandroid14.gloss.data.dictionary.FallbackOnlineDictionary
import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.OnlineDictionary
import io.github.rohandroid14.gloss.data.dictionary.OnlineResult
import io.github.rohandroid14.gloss.data.dictionary.Sense
import io.github.rohandroid14.gloss.data.dictionary.WikipediaApi
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WikipediaApiTest {
    private val requests = mutableListOf<String>()

    private fun api(answers: Map<String, String?>) = WikipediaApi { url ->
        val key = url.substringAfter("/page/summary/")
        requests += key
        answers[key]
    }

    @Test
    fun extractsTsundokuSummary() = runTest {
        val json = """
            {
              "type": "standard",
              "title": "Tsundoku",
              "description": "Japanese term",
              "extract": "Tsundoku is acquiring reading materials but letting them pile up in one's home without reading them. The term originated in the Meiji era."
            }
        """.trimIndent()

        val result = api(mapOf("Tsundoku" to json)).lookup("tsundoku") as OnlineResult.Found
        assertEquals("Tsundoku", result.match.word)
        val entry = result.match.entries.single()
        assertEquals("From Wikipedia", entry.partOfSpeech)
        assertEquals(
            "Tsundoku is acquiring reading materials but letting them pile up in one's home without reading them. The term originated in the Meiji era.",
            entry.senses.single().gloss,
        )
        assertEquals(listOf("tsundoku", "Tsundoku"), requests)
    }

    @Test
    fun matchesAccentedWikipediaTitleAndPreservesUnderscore() = runTest {
        val json = """
            {
              "type": "standard",
              "title": "Déjà vu",
              "extract": "The feeling that one has lived through the present situation before."
            }
        """.trimIndent()

        val result = api(mapOf("Deja_vu" to json)).lookup("deja vu") as OnlineResult.Found
        assertEquals("Déjà vu", result.match.word)
        assertEquals(listOf("deja%20vu", "Deja%20vu", "deja_vu", "Deja_vu"), requests)
    }

    @Test
    fun doesNotSplitSurrogatePairsWhenTruncating() = runTest {
        val noSpaces = "a".repeat(258) + "\uD83D\uDCDA" + "b".repeat(20)
        val json = """
            {
              "type": "standard",
              "title": "Emojiword",
              "extract": "$noSpaces"
            }
        """.trimIndent()

        val result = api(mapOf("Emojiword" to json)).lookup("Emojiword") as OnlineResult.Found
        val gloss = result.match.entries.single().senses.single().gloss
        assertTrue(gloss.endsWith("…"))
        assertTrue(!Character.isHighSurrogate(gloss[gloss.length - 2]))
    }

    @Test
    fun trimsLongExtractAtSentenceBoundary() = runTest {
        val first = "A".repeat(120) + "."
        val second = "B".repeat(160) + "."
        val third = "C".repeat(80) + "."
        val json = """
            {
              "type": "standard",
              "title": "Longword",
              "extract": "$first $second $third"
            }
        """.trimIndent()

        val result = api(mapOf("Longword" to json)).lookup("Longword") as OnlineResult.Found
        val gloss = result.match.entries.single().senses.single().gloss
        assertEquals(first, gloss)
        assertTrue(gloss.length <= 260)
    }

    @Test
    fun trimsSingleVeryLongSentenceWithin260Chars() = runTest {
        val singleSentence = List(40) { "syllable" }.joinToString(" ") + "."
        val json = """
            {
              "type": "standard",
              "title": "Marathon",
              "extract": "$singleSentence"
            }
        """.trimIndent()

        val result = api(mapOf("Marathon" to json)).lookup("Marathon") as OnlineResult.Found
        val gloss = result.match.entries.single().senses.single().gloss
        assertTrue("length was ${gloss.length}", gloss.length <= 260)
        assertTrue(gloss.endsWith("…"))
    }

    @Test
    fun rejectsDisambiguationAndTitleMismatchAndBlankExtract() = runTest {
        val disambiguation = """
            {
              "type": "disambiguation",
              "title": "Mercury",
              "extract": "Mercury may refer to several things."
            }
        """.trimIndent()
        val mismatch = """
            {
              "type": "standard",
              "title": "Something else",
              "extract": "An unrelated article."
            }
        """.trimIndent()
        val blankExtract = """
            {
              "type": "standard",
              "title": "Empty",
              "extract": "   "
            }
        """.trimIndent()
        val parentheticalTitle = """
            {
              "type": "standard",
              "title": "Fika (culture)",
              "extract": "Fika is a concept in Swedish culture."
            }
        """.trimIndent()

        assertEquals(OnlineResult.NotFound, api(mapOf("Mercury" to disambiguation)).lookup("Mercury"))
        assertEquals(OnlineResult.NotFound, api(mapOf("Query" to mismatch)).lookup("Query"))
        assertEquals(OnlineResult.NotFound, api(mapOf("Empty" to blankExtract)).lookup("Empty"))
        val found = api(mapOf("Fika" to parentheticalTitle)).lookup("fika") as OnlineResult.Found
        assertEquals("Fika", found.match.word)
    }

    @Test
    fun maps404ToNotFoundAndFailuresToUnavailable() = runTest {
        assertEquals(OnlineResult.NotFound, api(emptyMap()).lookup("missing"))
        assertEquals(OnlineResult.NotFound, api(emptyMap()).lookup("   "))
        assertEquals(OnlineResult.Unavailable, WikipediaApi { throw IOException("timeout") }.lookup("tsundoku"))
        assertEquals(OnlineResult.Unavailable, WikipediaApi { "<html>error</html>" }.lookup("tsundoku"))
        assertEquals(OnlineResult.Unavailable, WikipediaApi { "{}" }.lookup("tsundoku"))
    }

    @Test
    fun fallbackDictionaryChainsOnlyOnNotFound() = runTest {
        val foundPrimary = OnlineResult.Found(Match("alpha", listOf(DictionaryEntry("noun", senses = listOf(Sense("first"))))))
        val foundFallback = OnlineResult.Found(Match("beta", listOf(DictionaryEntry("From Wikipedia", senses = listOf(Sense("second"))))))
        var fallbackCalls = 0

        val fallback = OnlineDictionary {
            fallbackCalls++
            foundFallback
        }

        assertEquals(foundPrimary, FallbackOnlineDictionary({ foundPrimary }, fallback).lookup("alpha"))
        assertEquals(0, fallbackCalls)

        assertEquals(OnlineResult.Unavailable, FallbackOnlineDictionary({ OnlineResult.Unavailable }, fallback).lookup("alpha"))
        assertEquals(0, fallbackCalls)

        assertEquals(foundFallback, FallbackOnlineDictionary({ OnlineResult.NotFound }, fallback).lookup("beta"))
        assertEquals(1, fallbackCalls)
    }
}
