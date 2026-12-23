package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.decodeEntries
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import io.github.rohandroid14.gloss.data.dictionary.keysToTry
import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryEntryTest {
    @Test
    fun keyIgnoresCaseSpacingAndEdgePunctuation() {
        assertEquals("laconic", dictionaryKey("  Laconic. "))
        assertEquals("ad hoc", dictionaryKey("Ad   hoc"))
        assertEquals("ne'er-do-well", dictionaryKey("Ne’er-do-well"))
        assertEquals("", dictionaryKey(" ?! "))
    }

    @Test
    fun triesOtherWaysOfWritingAWord() {
        assertEquals(listOf("laconic"), keysToTry("laconic"))
        assertEquals(listOf("ad-hoc", "ad hoc", "adhoc"), keysToTry("ad-hoc"))
        assertTrue("hot dog" in keysToTry("hot dogs"))
        assertTrue("reader" in keysToTry("reader's"))
        assertTrue(keysToTry("").isEmpty())
    }

    @Test
    fun decodesEntriesCompressedAgainstAPreset() {
        val preset = """[{"p":"adj","i":["/","e":"From ","s":[{"g":""".toByteArray()
        val json = """[{"p":"adj","i":["/x/"],"e":"From Greek.","s":[{"g":"using few words","x":["A laconic reply."]}],"y":["terse"],"new":1}]"""
        val deflater = Deflater(9, true).apply {
            setDictionary(preset)
            setInput(json.toByteArray())
            finish()
        }
        val buffer = ByteArray(1000)
        val entry = decodeEntries(buffer.copyOf(deflater.deflate(buffer)), preset).single()

        assertEquals("adjective", entry.partOfSpeech)
        assertEquals(listOf("/x/"), entry.ipa)
        assertEquals("From Greek.", entry.etymology)
        assertEquals("using few words", entry.senses.single().gloss)
        assertEquals(emptyList<String>(), entry.senses.single().tags)
        assertEquals(listOf("A laconic reply."), entry.senses.single().examples)
    }
}
