package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.Match
import io.github.rohandroid14.gloss.data.dictionary.OnlineResult
import io.github.rohandroid14.gloss.domain.DefinitionLookup
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefinitionLookupTest {
    private val asked = mutableListOf<String>()
    private val found = mutableListOf<String>()
    private val unknown = mutableListOf<String>()

    private fun lookup(offline: Set<String> = emptySet(), online: (String) -> OnlineResult) = DefinitionLookup(
        offline = { key -> Match(key, emptyList()).takeIf { key in offline } },
        online = { key -> online(key).also { asked += key } },
        found = { key, _ -> found += key },
        notFound = { key -> unknown += key },
    )

    @Test
    fun asksOnlineOnlyForWordsMissingOffline() = runTest {
        val finished = lookup(offline = setOf("a")) { if (it == "b") OnlineResult.Found(Match(it, emptyList())) else OnlineResult.NotFound }
            .run(listOf("a", "b", "c"))

        assertTrue(finished)
        assertEquals(listOf("b", "c"), asked)
        assertEquals(listOf("a", "b"), found)
        assertEquals(listOf("c"), unknown)
    }

    @Test
    fun aServiceThatIsDownIsNotAskedForEveryWord() = runTest {
        val finished = lookup(offline = setOf("e")) { OnlineResult.Unavailable }.run(listOf("a", "b", "c", "d", "e"))

        assertFalse(finished)
        assertEquals(listOf("a", "b"), asked)
        assertEquals(listOf("e"), found)
        assertTrue(unknown.isEmpty())
    }

    @Test
    fun unknownWordsAreAskedForAgainAfterAMonth() {
        val now = 100.days.inWholeMilliseconds
        fun due(checked: Long) = DefinitionLookup.due(listOf("a"), mapOf("a" to checked), now)

        assertEquals(listOf("a"), DefinitionLookup.due(listOf("a"), emptyMap(), now))
        assertTrue(due(now - 29.days.inWholeMilliseconds).isEmpty())
        assertEquals(listOf("a"), due(now - 30.days.inWholeMilliseconds))
        assertEquals("the clock was set back", listOf("a"), due(now + 1))
    }
}
