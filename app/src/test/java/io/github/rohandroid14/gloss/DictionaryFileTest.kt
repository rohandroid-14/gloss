package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.dictionary.DictionaryFile
import io.github.rohandroid14.gloss.data.dictionary.DictionaryUnavailableException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DictionaryFileTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val dir get() = File(folder.root, "dictionary")

    /** A SQLite header for two pages of 4096 bytes, and that many bytes. */
    private fun database(fingerprint: Byte) = ByteArray(8192) { it.toByte() }.also {
        "SQLite format 3".toByteArray().copyInto(it)
        byteArrayOf(0x10, 0).copyInto(it, 16)
        byteArrayOf(0, 0, 0, 2).copyInto(it, 28)
        byteArrayOf(0, 0, 0, fingerprint).copyInto(it, 60)
    }

    private fun failingAfter(bytes: Int): InputStream = SequenceInputStream(
        database(1).inputStream(0, bytes),
        object : InputStream() {
            override fun read(): Int = throw IOException("interrupted")
        },
    )

    @Test
    fun copiesOnceAndAgainWhenTheContentChanges() {
        var opened = 0
        fun unpack(fingerprint: Byte) = DictionaryFile(dir) { opened++; database(fingerprint).inputStream() }.unpack()

        val first = unpack(1)
        assertArrayEquals(database(1), first.readBytes())
        assertEquals(2, opened)
        assertEquals(first, unpack(1))
        assertEquals("only the header was read", 3, opened)

        val second = unpack(2)
        assertArrayEquals(database(2), second.readBytes())
        assertEquals("the old copy is gone", listOf(second), dir.listFiles()!!.toList())
    }

    @Test
    fun removesCopiesOfOlderAppVersionsAndLeftovers() {
        dir.mkdirs()
        File(dir, "v1.db").writeText("old")
        File(dir, "partial").writeText("half")
        val file = DictionaryFile(dir) { database(1).inputStream() }.unpack()
        assertEquals(listOf(file), dir.listFiles()!!.toList())
    }

    @Test
    fun anInterruptedCopyIsNeverUsed() {
        val error = assertThrows(DictionaryUnavailableException::class.java) { DictionaryFile(dir) { failingAfter(5000) }.unpack() }
        assertFalse(error.storageFull)
        assertTrue(dir.listFiles()!!.isEmpty())

        val truncated = DictionaryFile(dir) { database(1).inputStream(0, 5000) }
        assertThrows(DictionaryUnavailableException::class.java) { truncated.unpack() }
        assertTrue(dir.listFiles()!!.isEmpty())

        assertArrayEquals(database(1), DictionaryFile(dir) { database(1).inputStream() }.unpack().readBytes())
    }

    @Test
    fun saysWhenStorageIsFull() {
        val full = DictionaryFile(dir, reserve = { _, _ -> throw IOException("no space") }) { database(1).inputStream() }
        val error = assertThrows(DictionaryUnavailableException::class.java) { full.unpack() }
        assertTrue(error.storageFull)
        assertEquals(8192, error.neededBytes)
        assertTrue(dir.listFiles()!!.isEmpty())
    }
}
