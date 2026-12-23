package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.decodeEntry
import io.github.rohandroid14.gloss.data.dictionary.dictionaryKey
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.assertEquals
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
    fun decodesCompressedEntry() {
        val json = """{"i":["/x/"],"e":"From Greek.","s":[{"g":"using few words","t":[],"x":["A laconic reply."]}],"y":["terse"],"new":1}"""
        val bytes = ByteArrayOutputStream().also { out -> DeflaterOutputStream(out).use { it.write(json.toByteArray()) } }

        val entry = decodeEntry("adj", bytes.toByteArray())

        assertEquals("adjective", entry.partOfSpeech)
        assertEquals("From Greek.", entry.etymology)
        assertEquals("using few words", entry.senses.single().gloss)
        assertEquals(listOf("A laconic reply."), entry.senses.single().examples)
    }
}
