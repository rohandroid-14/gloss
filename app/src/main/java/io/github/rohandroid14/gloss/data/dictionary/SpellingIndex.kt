package io.github.rohandroid14.gloss.data.dictionary

import java.text.Normalizer
import kotlin.math.log2

private val accents = Regex("\\p{Mn}+")
private val separators = Regex("[\\s'.-]")

/** [key] without accents, spaces, hyphens and apostrophes. Must match plain_letters() in tools/build_dictionary.py. */
fun plainLetters(key: String): String {
    val ligatures = key.replace("æ", "ae").replace("œ", "oe").replace("ø", "o").replace("ß", "ss")
    return Normalizer.normalize(ligatures, Normalizer.Form.NFD).replace(accents, "").replace(separators, "")
}

/** Turns a word into a code shared by words that sound alike. The rules come with the dictionary. */
class SoundCode(rules: List<List<String>>) {
    private val rules = rules.map { (pattern, replacement) -> Regex(pattern) to replacement }

    fun of(plain: String): String = rules.fold(plain) { text, (pattern, new) -> pattern.replace(text, new) }.take(12)
}

/**
 * All headwords in memory, to find the ones that look like a misspelled or misheard word.
 *
 * [text] has one word per line; the position is the headword's id, counted from 1, and lower ids are commoner words.
 * Lines "word TAB id" hold other spellings.
 */
class SpellingIndex(private val text: ByteArray) {
    private val starts: IntArray
    private val letters: IntArray

    /** Ids of the lines after the headwords. */
    private val otherIds: IntArray
    private val headwords: Int

    init {
        var lines = 0
        var tabs = 0
        for (byte in text) if (byte == NEWLINE) lines++ else if (byte == TAB) tabs++
        starts = IntArray(lines + 1)
        letters = IntArray(lines)
        otherIds = IntArray(tabs)
        headwords = lines - tabs
        var at = 0
        for (line in 0 until lines) {
            starts[line] = at
            var set = 0
            var byte = text[at]
            while (byte != NEWLINE && byte != TAB) {
                set = set or bit(byte)
                byte = text[++at]
            }
            letters[line] = set
            if (byte == TAB) {
                var id = 0
                while (text[++at] != NEWLINE) id = id * 10 + (text[at] - '0'.code.toByte())
                otherIds[line - headwords] = id
            }
            at++
        }
        starts[lines] = at
    }

    /** Ids of the best matches for [plain], best first. [sameSound] holds the ids of headwords with the same sound code. */
    fun closest(plain: String, sameSound: Set<Int>, limit: Int): List<Int> {
        val query = plain.encodeToByteArray()
        if (query.isEmpty() || limit < 1) return emptyList()
        val allowed = when (query.size) {
            in 1..3 -> 10
            in 4..5 -> 14
            in 6..8 -> 20
            else -> 26
        }
        val best = Best(limit)
        val distance = SpellingDistance(query)

        fun compare(line: Int, sounds: Boolean, most: Int) {
            val id = if (line < headwords) line + 1 else otherIds[line - headwords]
            val cost = distance.to(text, starts[line], end(line), most)
            if (cost > most) return
            val firstLetter = if (sounds || text[starts[line]] == query[0]) 0.0 else 4.0
            best.add(id, cost * (if (sounds) 0.55 else 1.0) + firstLetter + rarity(id))
        }

        // The likeliest first, because every good match makes the search below faster.
        for (id in sameSound) if (id <= headwords) compare(id - 1, true, maxOf(allowed, 5 * query.size))
        val set = query.fold(0) { set, letter -> set or bit(letter) }
        var most = allowed
        for (line in letters.indices) {
            // Later words are rarer, so they must be nearer to get into the list.
            if (line and 255 == 0) most = if (line < headwords) minOf(allowed, (best.worst - rarity(line + 1)).toInt()) else allowed
            if (most < 0) continue
            // Most words differ in too many letters, which this finds without comparing them.
            if (Integer.bitCount(letters[line] xor set) > most / 5 + 1) continue
            if (end(line) - starts[line] - query.size !in -3..3) continue
            compare(line, false, most)
        }
        return best.ids()
    }

    private fun end(line: Int): Int {
        var end = starts[line + 1] - 1
        if (line >= headwords) while (text[end] != TAB) end--
        return end
    }

    private fun rarity(id: Int) = 0.75 * log2(id.toDouble())

    /** The [size] best ids, each once. */
    private class Best(private val size: Int) {
        private val found = ArrayList<Pair<Int, Double>>()

        /** What a new id has to beat. */
        var worst = Double.MAX_VALUE
            private set

        fun add(id: Int, rank: Double) {
            if (rank >= worst) return
            val known = found.indexOfFirst { it.first == id }
            if (known >= 0) {
                if (found[known].second <= rank) return
                found.removeAt(known)
            }
            found.add(found.count { it.second <= rank }, id to rank)
            if (found.size > size) found.removeAt(size)
            if (found.size == size) worst = found.last().second
        }

        fun ids() = found.map { it.first }
    }

    private companion object {
        const val NEWLINE = '\n'.code.toByte()
        const val TAB = '\t'.code.toByte()

        fun bit(letter: Byte) = 1 shl (letter.toInt() and 31)
    }
}

/**
 * Edit distance to [query] in tenths of an edit, where slips that are common in writing by ear cost less:
 * doubled letters, vowels, a silent h, swapped neighbours and letters with similar sounds.
 */
internal class SpellingDistance(private val query: ByteArray) {
    private val queryGaps = IntArray(query.size) { gap(query, it, 0) }
    private var beforePrevious = IntArray(query.size + 1)
    private var previous = IntArray(query.size + 1)
    private var current = IntArray(query.size + 1)

    /** The distance to text[start until end], or a number above [limit] as soon as it cannot be within it. */
    fun to(text: ByteArray, start: Int, end: Int, limit: Int): Int {
        previous[0] = 0
        for (j in query.indices) previous[j + 1] = previous[j] + queryGaps[j]
        var previousLeast = 0
        for (i in start until end) {
            val gap = gap(text, i, start)
            current[0] = previous[0] + gap
            var least = current[0]
            for (j in query.indices) {
                var cost = minOf(previous[j] + swap(text[i], query[j]), previous[j + 1] + gap, current[j] + queryGaps[j])
                if (i > start && j > 0 && text[i] == query[j - 1] && text[i - 1] == query[j]) {
                    cost = minOf(cost, beforePrevious[j - 1] + 3)
                }
                current[j + 1] = cost
                if (cost < least) least = cost
            }
            if (least > limit && previousLeast > limit) return limit + 1
            previousLeast = least
            val reuse = beforePrevious
            beforePrevious = previous
            previous = current
            current = reuse
        }
        return previous[query.size]
    }

    private companion object {
        val similar = listOf("ckqgx", "szcx", "fvpb", "dt", "mn", "jg", "lr", "wv")

        /** swapCost[a * 128 + b] */
        val swapCost = ByteArray(128 * 128) { pair ->
            val a = (pair / 128).toChar()
            val b = (pair % 128).toChar()
            when {
                a == b -> 0
                isVowel(a) && isVowel(b) -> 5
                similar.any { a in it && b in it } -> 5
                else -> 10
            }
        }

        fun isVowel(letter: Char) = letter in "aeiouy"

        fun swap(a: Byte, b: Byte): Int = when {
            a == b -> 0
            a < 0 || b < 0 -> 10
            else -> swapCost[a * 128 + b].toInt()
        }

        fun gap(text: ByteArray, at: Int, start: Int): Int = when {
            at > start && text[at] == text[at - 1] -> 3
            text[at] == 'h'.code.toByte() -> 5
            text[at] >= 0 && isVowel(text[at].toInt().toChar()) -> 7
            else -> 10
        }
    }
}
