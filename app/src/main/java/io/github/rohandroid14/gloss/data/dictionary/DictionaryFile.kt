package io.github.rohandroid14.gloss.data.dictionary

import android.annotation.SuppressLint
import java.io.DataInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.IOException
import java.io.InputStream

/**
 * Copies the dictionary out of the APK, because SQLite cannot read it there.
 *
 * The file name holds the fingerprint that the build script stores in the database header, so a changed
 * dictionary is copied again by itself. The copy gets its final name only when it is complete.
 */
class DictionaryFile(
    private val dir: File,
    /** Makes sure the given number of bytes can be written, or throws IOException. */
    private val reserve: (FileDescriptor, Long) -> Unit = { _, _ -> },
    private val open: () -> InputStream,
) {
    @SuppressLint("UsableSpace") // Only explains a failure; [reserve] is what counts clearable caches.
    fun unpack(): File {
        var needed = 0L
        var reserving = false
        val partial = File(dir, "partial")
        try {
            val header = open().use(::readHeader)
            needed = header.bytes
            val target = File(dir, "%08x-%d.db".format(header.fingerprint, header.bytes))
            if (target.length() == header.bytes) return target

            dir.mkdirs()
            // Older versions go first, so that the new one fits.
            delete()
            partial.outputStream().use { out ->
                reserving = true
                reserve(out.fd, header.bytes)
                reserving = false
                val copied = open().use { it.copyTo(out, 1 shl 16) }
                if (copied != header.bytes) throw IOException("Expected ${header.bytes} bytes, got $copied")
                out.fd.sync()
            }
            if (!partial.renameTo(target)) throw IOException("Could not rename the dictionary")
            return target
        } catch (e: IOException) {
            partial.delete()
            val storageFull = reserving || (needed > 0 && dir.usableSpace < needed)
            throw DictionaryUnavailableException(storageFull, needed, e)
        }
    }

    /** Removes every copy. */
    fun delete() = dir.listFiles().orEmpty().forEach { it.delete() }

    private class Header(val fingerprint: Int, val bytes: Long)

    /** See https://www.sqlite.org/fileformat.html#the_database_header */
    private fun readHeader(input: InputStream): Header {
        val header = ByteArray(100).also { DataInputStream(input).readFully(it) }
        if (header.decodeToString(0, 15) != "SQLite format 3") throw IOException("Not a dictionary")
        fun number(at: Int, size: Int) = (at until at + size).fold(0L) { n, i -> n shl 8 or (header[i].toLong() and 0xff) }
        val pageSize = number(16, 2).let { if (it == 1L) 65536 else it }
        return Header(fingerprint = number(60, 4).toInt(), bytes = pageSize * number(28, 4))
    }
}
