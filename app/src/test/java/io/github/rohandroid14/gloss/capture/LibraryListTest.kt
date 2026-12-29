package io.github.rohandroid14.gloss.capture

import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.domain.LearningState
import io.github.rohandroid14.gloss.domain.LibraryQuery
import io.github.rohandroid14.gloss.domain.LibrarySort
import io.github.rohandroid14.gloss.domain.Source
import io.github.rohandroid14.gloss.domain.addedText
import io.github.rohandroid14.gloss.domain.groupLetter
import io.github.rohandroid14.gloss.domain.matching
import io.github.rohandroid14.gloss.domain.nextReviewText
import io.github.rohandroid14.gloss.domain.sourcesOf
import io.github.rohandroid14.gloss.domain.usageOf
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryListTest {
    private val words = listOf(
        word("susurrus", addedAt = 5, dueAt = 50) { copy(sourceTitle = "Dracula", note = "Leaves at night") },
        word("Éclat", addedAt = 4, dueAt = 10) { copy(schedule = schedule.copy(lastReviewedAt = 1, intervalDays = 3)) },
        word("halcyon", addedAt = 3, dueAt = 30) {
            copy(sourceTitle = "dracula ", schedule = schedule.copy(lastReviewedAt = 1, intervalDays = 40))
        },
        word("zyx", addedAt = 2, dueAt = 0) { copy(definitionPending = true, entries = emptyList()) },
        word("night", addedAt = 1, dueAt = 20) { copy(sourceTitle = "Emma", sourceType = SourceType.VIDEO) },
    )

    private fun terms(query: LibraryQuery) = words.matching(query).map { it.term }

    @Test
    fun sortsThreeWays() {
        assertEquals(words.map { it.term }, terms(LibraryQuery()))
        assertEquals(listOf("Éclat", "halcyon", "night", "susurrus", "zyx"), terms(LibraryQuery(sort = LibrarySort.A_TO_Z)))
        assertEquals(listOf("Éclat", "night", "halcyon", "susurrus", "zyx"), terms(LibraryQuery(sort = LibrarySort.DUE_SOONEST)))
    }

    @Test
    fun searchesWordMeaningNoteAndSourceWithWordsByNameFirst() {
        assertEquals(listOf("night", "susurrus"), terms(LibraryQuery("Night")))
        assertEquals(listOf("Éclat"), terms(LibraryQuery("eclat")))
        assertEquals(listOf("susurrus", "halcyon"), terms(LibraryQuery("drac")))
        assertEquals(listOf("halcyon"), terms(LibraryQuery("meaning of hal")))
        assertEquals(emptyList<String>(), terms(LibraryQuery("nothing")))
    }

    @Test
    fun filtersByStateAndSource() {
        assertEquals(listOf("Éclat"), terms(LibraryQuery(state = LearningState.LEARNING)))
        assertEquals(listOf("halcyon"), terms(LibraryQuery(state = LearningState.MEMORIZED)))
        assertEquals(listOf("susurrus", "halcyon"), terms(LibraryQuery(source = "Dracula")))
        assertEquals(listOf("halcyon"), terms(LibraryQuery("hal", state = LearningState.MEMORIZED, source = "Dracula")))
    }

    @Test
    fun listsEachSourceOnceNewestFirst() = assertEquals(
        listOf(Source("Dracula", SourceType.BOOK), Source("Emma", SourceType.VIDEO)), sourcesOf(words),
    )

    @Test
    fun describesDates() {
        val day = 86_400_000L
        val now = Instant.parse("2026-12-23T10:00:00Z").toEpochMilli()
        fun added(at: Long) = addedText(word("a", addedAt = at), now, ZoneOffset.UTC)
        fun next(at: Long) = nextReviewText(word("a", dueAt = at), now, ZoneOffset.UTC)
        assertEquals("Added today", added(now - 1))
        assertEquals("Added yesterday", added(now - 11 * 3_600_000))
        assertEquals("Added 13 December 2026", added(now - 10 * day))
        assertEquals("Ready to review", next(now))
        assertEquals("Next review later today", next(now + 600_000))
        assertEquals("Next review tomorrow", next(now + 15 * 3_600_000))
        assertEquals("Next review in 4 days", next(now + 4 * day))
        assertEquals("Next review 2 April 2027", next(now + 100 * day))
    }

    @Test
    fun keepsOnlyUsefulLabels() = assertEquals("literary, not formal", usageOf(listOf("countable", "literary", "uncountable", "not-formal")))

    @Test
    fun groupsTermsByStartingLetter() {
        assertEquals('E', groupLetter("Éclat"))
        assertEquals('A', groupLetter("apple"))
        assertEquals('Z', groupLetter("  zebra"))
        assertEquals('#', groupLetter("123"))
        assertEquals('#', groupLetter(""))
    }

    @Test
    fun placesAlphabeticalLetterBoundariesOnlyBetweenDifferentLetters() {
        val sample = listOf(word("zephyr"), word("apricot"), word("echo"), word("apple"))
            .matching(LibraryQuery(sort = LibrarySort.A_TO_Z))
        assertEquals(listOf("apple", "apricot", "echo", "zephyr"), sample.map { it.term })

        val showRules = sample.mapIndexed { index, word ->
            val nextLetter = sample.getOrNull(index + 1)?.let { groupLetter(it.term) }
            nextLetter != null && groupLetter(word.term) != nextLetter
        }
        assertEquals(listOf(false, true, true, false), showRules)
    }

    @Test
    fun usesConciseSortLabels() {
        assertEquals("Recent", LibrarySort.NEWEST.label)
        assertEquals("recent", LibrarySort.NEWEST.inText)
        assertEquals("Alphabetical", LibrarySort.A_TO_Z.label)
        assertEquals("alphabetical", LibrarySort.A_TO_Z.inText)
        assertEquals("Due soonest", LibrarySort.DUE_SOONEST.label)
    }
}
