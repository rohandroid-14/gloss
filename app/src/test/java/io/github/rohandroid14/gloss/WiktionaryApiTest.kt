package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.OnlineResult
import io.github.rohandroid14.gloss.data.dictionary.WiktionaryApi
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uses recorded answers of freedictionaryapi.com. */
class WiktionaryApiTest {
    private val requests = mutableListOf<String>()

    private fun recorded(name: String) = checkNotNull(javaClass.getResource("/wiktionary/$name.json")).readText()

    private fun api(vararg answers: Pair<String, String>) = WiktionaryApi { url ->
        requests += url.substringAfter("/entries/en/")
        recorded(answers.toMap()[requests.last()] ?: "unknown")
    }

    private suspend fun WiktionaryApi.find(text: String) = (lookup(text) as OnlineResult.Found).match

    @Test
    fun mapsAnEntry() = runTest {
        val match = api("petrichor" to "petrichor").find("petrichor")
        val entry = match.entries.single()

        assertEquals("petrichor", match.word)
        assertEquals("noun", entry.partOfSpeech)
        assertEquals("broken pronunciations are left out", emptyList<String>(), entry.ipa)
        assertTrue(entry.senses.first().gloss.startsWith("The distinctive scent"))
        assertEquals("uncountable is not worth a label", emptyList<String>(), entry.senses.first().tags)
        assertTrue(entry.senses.first().examples.first().startsWith("Though it had yet to begin raining"))
    }

    @Test
    fun labelsAreNotRepeatedInTheDefinition() = runTest {
        val entry = api("kick%20the%20bucket" to "idiom").find("Kick the  bucket.").entries.single()

        assertEquals("To die.", entry.senses.first().gloss)
        assertTrue("idiomatic" in entry.senses.first().tags)
        assertEquals("The old horse finally kicked the bucket.", entry.senses.first().examples.first())
        assertEquals(listOf("/ˈkɪk ðə ˈbʌkɪt/"), entry.ipa)
    }

    @Test
    fun triesLowerCaseBecauseTheServiceTellsCaseApart() = runTest {
        assertEquals("petrichor", api("petrichor" to "petrichor").find("Petrichor").word)
        assertEquals(listOf("Petrichor", "petrichor"), requests)
    }

    @Test
    fun namesAreFoundWithoutTheirCapital() = runTest {
        api("Sisyphus" to "petrichor").find("sisyphus")
        assertEquals(listOf("sisyphus", "Sisyphus"), requests)
    }

    @Test
    fun crossReferencesAreNotDefinitions() = runTest {
        val entry = api("obfuscated" to "obfuscated").find("obfuscated").entries.single()
        assertEquals("adjective", entry.partOfSpeech)

        // "colour" is only described as a spelling of "color", so that word is asked for.
        requests.clear()
        assertEquals("petrichor", api("colour" to "colour", "color" to "petrichor").find("colour").word)
        assertEquals(listOf("colour", "color"), requests)
    }

    @Test
    fun aSlowServiceCanBeGivenUpAtOnce() = runBlocking {
        val blocked = CountDownLatch(1)
        val api = WiktionaryApi { blocked.await(20, TimeUnit.SECONDS); "{}" }
        val time = measureTime { assertNull(withTimeoutOrNull(100) { api.lookup("petrichor") }) }
        blocked.countDown()
        assertTrue("took $time", time < 5.seconds)
    }

    @Test
    fun tellsUnknownWordsFromFailures() = runTest {
        assertEquals(OnlineResult.NotFound, api().lookup("zzqqx"))
        assertEquals(OnlineResult.NotFound, api().lookup("?"))
        assertEquals(OnlineResult.Unavailable, WiktionaryApi { throw IOException("timeout") }.lookup("petrichor"))
        assertEquals(OnlineResult.Unavailable, WiktionaryApi { "<html>Sign in to the Wi-Fi</html>" }.lookup("petrichor"))
        assertEquals(OnlineResult.Unavailable, WiktionaryApi { "{}" }.lookup("petrichor"))
    }
}
