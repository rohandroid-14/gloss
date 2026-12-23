package io.github.rohandroid14.gloss.capture

import io.github.rohandroid14.gloss.ui.add.WordFinder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordFinderTest {
    private val finder = WordFinder(
        FakeDictionary(
            words = listOf("laconic", "laconism", "conic", "run", "runt", "vacuum", "petrichor").associateWith { listOf(entry(it)) },
            forms = mapOf("ran" to "run"),
            close = mapOf("laconic" to listOf("laconic", "laconism", "conic"), "petricor" to listOf("petrichor")),
        ),
    )

    private suspend fun heard(vararg said: String, spelling: Boolean = false) = finder.heard(said.toList(), spelling)!!

    @Test
    fun putsTheExactWordFirstAndSimilarOnesAfter() = runTest {
        val found = heard("Laconic.")
        assertEquals("laconic", found.exact?.word)
        assertEquals(listOf("laconic", "laconism", "conic"), found.matches.map { it.word })
    }

    @Test
    fun prefersAnAlternativeTheDictionaryKnows() = runTest {
        val found = heard("petri core", "petrichor")
        assertEquals("petrichor", found.word)
        assertEquals("petrichor", found.exact?.word)
    }

    @Test
    fun joinsAWordHeardAsTwo() = runTest { assertEquals("laconic", heard("la conic").exact?.word) }

    @Test
    fun keepsTheOrderOfKnownAlternatives() = runTest {
        assertEquals(listOf("conic", "laconic"), heard("conic", "laconic").matches.map { it.word })
    }

    @Test
    fun offersSimilarWordsForAnUnknownOne() = runTest {
        val found = heard("petricor")
        assertNull(found.exact)
        assertEquals("petricor", found.word)
        assertEquals(listOf("petrichor"), found.matches.map { it.word })
    }

    @Test
    fun findsTheBaseWordOfAnInflection() = runTest {
        val found = heard("ran")
        assertEquals("ran", found.word)
        assertEquals("run", found.exact?.word)
    }

    @Test
    fun readsLettersWithAndWithoutSpellingMode() = runTest {
        assertEquals("laconic", heard("L A C O N I C").exact?.word)
        assertEquals("laconic", heard("ell ay see oh en eye see", spelling = true).exact?.word)
        assertEquals("vacuum", heard("V A C double U M", spelling = true).exact?.word)
        assertNull(finder.heard(listOf("7"), spelling = true))
    }

    @Test
    fun typedTextFindsLongerWordsAndFallsBackToSimilarOnes() = runTest {
        assertEquals(listOf("laconic", "laconism"), finder.typed("lacon").matches.map { it.word })
        assertNull(finder.typed("lacon").exact)
        assertEquals(listOf("petrichor"), finder.typed("petricor").matches.map { it.word })
        assertEquals(listOf("run"), finder.typed("ran ").matches.map { it.word })
    }

    @Test
    fun aCorrectionCanBeSaidOrSpelled() = runTest {
        assertEquals("laconic", finder.corrected(listOf("la conic"))?.exact?.word)
        assertEquals("laconic", finder.corrected(listOf("ell ay see oh en eye see"))?.exact?.word)
        assertEquals("zq", finder.corrected(listOf("zed queue"))?.word)
        assertEquals("flibber", finder.corrected(listOf("flibber"))?.word)
        assertNull(finder.corrected(listOf("?")))
    }
}
