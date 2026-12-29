package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.data.db.Review
import io.github.rohandroid14.gloss.data.db.ReviewKind
import io.github.rohandroid14.gloss.data.db.SourceType
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.domain.Span
import io.github.rohandroid14.gloss.domain.Stats
import io.github.rohandroid14.gloss.domain.heatLevel
import io.github.rohandroid14.gloss.domain.nextMidnight
import io.github.rohandroid14.gloss.domain.stats
import io.github.rohandroid14.gloss.domain.streak
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun at(text: String, zone: ZoneId = kolkata) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private var ids = 0L

    private fun word(
        added: String,
        zone: ZoneId = kolkata,
        source: String = "",
        type: SourceType = SourceType.BOOK,
        schedule: Schedule = Schedule(0),
    ) = (++ids).let { Word(it, "w$it", "w$it", sourceTitle = source, sourceType = type, addedAt = at(added, zone), schedule = schedule) }

    private fun stats(
        words: List<Word>,
        now: String,
        zone: ZoneId = kolkata,
        firstDay: DayOfWeek = DayOfWeek.MONDAY,
        reviews: List<Review> = emptyList(),
    ): Stats = stats(words, reviews, at(now, zone), zone, firstDay)

    private fun Stats.counts(span: Span) = added.getValue(span).map { it.count }

    @Test
    fun emptyLibrary() {
        val stats = stats(emptyList(), "2026-12-23T12:00")
        assertEquals(0, stats.total)
        assertEquals(0, stats.streak)
        assertEquals(List(7) { 0 }, stats.counts(Span.DAYS))
        assertEquals(List(8) { 0 }, stats.counts(Span.WEEKS))
        assertEquals(List(12) { 0 }, stats.counts(Span.MONTHS))
        assertEquals(12, stats.heatmap.size)
        assertTrue(stats.heatmap.all { it.size == 7 })
        assertTrue(stats.topSources.isEmpty() && stats.types.isEmpty())
    }

    @Test
    fun midnightSeparatesDays() {
        val words = listOf(word("2026-12-22T23:59:59"), word("2026-12-23T00:00"), word("2026-12-23T00:01"))
        val stats = stats(words, "2026-12-23T00:02") // A Wednesday.
        assertEquals(listOf(0, 1, 2, 0, 0, 0, 0), stats.counts(Span.DAYS))
        assertEquals(2, stats.streak)
    }

    @Test
    fun weekStartsOnTheGivenDay() {
        val words = listOf(word("2026-12-19T12:00"), word("2026-12-20T12:00"), word("2026-12-21T12:00")) // Sat, Sun, Mon
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 0), stats(words, "2026-12-23T12:00").counts(Span.DAYS))
        assertEquals(listOf(1, 1, 0, 0, 0, 0, 0), stats(words, "2026-12-23T12:00", firstDay = DayOfWeek.SUNDAY).counts(Span.DAYS))
        val saturday = stats(words, "2026-12-23T12:00", firstDay = DayOfWeek.SATURDAY)
        assertEquals(listOf(1, 1, 1, 0, 0, 0, 0), saturday.counts(Span.DAYS))
        assertEquals(DayOfWeek.SATURDAY, saturday.heatmap.first().first().from.dayOfWeek)
        // On the first day of a week, that day is already in the current week.
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 0), stats(words, "2026-12-21T12:00").counts(Span.DAYS))
    }

    @Test
    fun weeksAndMonthsEndWithTheCurrentOne() {
        val words = listOf(
            word("2026-12-23T09:00"), word("2026-12-20T09:00"), word("2026-11-30T09:00"),
            word("2026-01-01T00:00"), word("2025-12-31T23:59"),
        )
        val stats = stats(words, "2026-12-23T12:00")
        assertEquals(listOf(0, 0, 0, 0, 1, 0, 1, 1), stats.counts(Span.WEEKS))
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2), stats.counts(Span.MONTHS))
        assertEquals(LocalDate.of(2026, 1, 1), stats.added.getValue(Span.MONTHS).first().from)
    }

    @Test
    fun monthsWorkOnTheLastDayOfALongMonth() {
        val months = stats(emptyList(), "2026-03-31T12:00").added.getValue(Span.MONTHS)
        assertEquals((1..12).toSet(), months.map { it.from.monthValue }.toSet())
        assertEquals(LocalDate.of(2026, 4, 1), months.last().until)
    }

    @Test
    fun travelMovesWordsToTheLocalDay() {
        val words = listOf(word("2026-12-23T01:00", kolkata)) // 20:30 on the 22nd in Berlin.
        assertEquals(LocalDate.of(2026, 12, 23), stats(words, "2026-12-23T12:00", kolkata).addedDay())
        assertEquals(LocalDate.of(2026, 12, 22), stats(words, "2026-12-23T12:00", berlin).addedDay())
    }

    private fun Stats.addedDay() = heatmap.flatten().single { it.count > 0 }.from

    @Test
    fun clockChangesDoNotLoseOrMoveDays() {
        // Berlin: 23 hours on 29 March 2026, 25 hours on 25 October 2026.
        val spring = listOf("2026-03-28T23:30", "2026-03-29T00:30", "2026-03-29T23:30", "2026-03-30T00:30").map { word(it, berlin) }
        assertEquals(listOf(0, 0, 0, 0, 0, 1, 2), stats(spring, "2026-03-29T23:45", berlin).counts(Span.DAYS))
        assertEquals(3, stats(spring, "2026-03-30T12:00", berlin).streak)
        val autumn = listOf("2026-10-24T23:30", "2026-10-25T00:30", "2026-10-25T23:30", "2026-10-26T00:30").map { word(it, berlin) }
        assertEquals(3, stats(autumn, "2026-10-26T12:00", berlin).streak)
        assertEquals(listOf(1, 2, 1), stats(autumn, "2026-10-26T12:00", berlin).heatmap.flatten().map { it.count }.filter { it > 0 })
    }

    @Test
    fun nextMidnightFollowsTheCalendar() {
        val hour = 3_600_000L
        fun until(now: String, zone: ZoneId) = nextMidnight(at(now, zone), zone) - at(now, zone)
        assertEquals(24 * hour, until("2026-12-23T00:00", kolkata))
        assertEquals(1000L, until("2026-12-23T23:59:59", kolkata))
        assertEquals(23 * hour, until("2026-03-29T00:00", berlin))
        assertEquals(25 * hour, until("2026-10-25T00:00", berlin))
        // In Beirut the clock jumps from 00:00 to 01:00, so 29 March 2026 has no midnight at all.
        assertEquals(hour, until("2026-03-28T23:00", ZoneId.of("Asia/Beirut")))
    }

    @Test
    fun streakSurvivesUntilTheDayIsOver() {
        val today = LocalDate.of(2026, 12, 23)
        fun days(vararg back: Long) = back.map(today::minusDays).toSet()
        assertEquals(0, streak(emptySet(), today))
        assertEquals(1, streak(days(0), today))
        assertEquals(3, streak(days(0, 1, 2, 4), today))
        assertEquals(2, streak(days(1, 2), today)) // Nothing yet today.
        assertEquals(0, streak(days(2, 3), today))
        assertEquals(1, streak(days(0, -1), today)) // A word dated tomorrow, after travelling west.
    }

    @Test
    fun statesAndReviews() {
        val words = listOf(
            word("2026-12-01T10:00"),
            word("2026-12-01T10:00", schedule = Schedule(0, intervalDays = 20, lastReviewedAt = 1)),
            word("2026-12-01T10:00", schedule = Schedule(0, intervalDays = 21, lastReviewedAt = 1)),
            word("2026-12-01T10:00", schedule = Schedule(0, intervalDays = 90, lastReviewedAt = 1)),
        )
        val reviews = listOf("2026-12-20T23:59", "2026-12-21T00:00", "2026-12-23T08:00")
            .map { Review(wordId = 1, reviewedAt = at(it), rating = Rating.GOOD, kind = ReviewKind.QUIZ) }
        val stats = stats(words, "2026-12-23T12:00", reviews = reviews)
        assertEquals(listOf(2, 1, 1), listOf(stats.memorized, stats.learning, stats.new))
        assertEquals(2, stats.reviewsThisWeek)
    }

    @Test
    fun heatmapCoversTwelveWeeksWithoutGaps() {
        val days = stats(emptyList(), "2026-12-23T12:00").heatmap.flatten().map { it.from }
        assertEquals((0L until 84).map(LocalDate.of(2026, 10, 5)::plusDays), days)
        assertEquals(listOf(0, 1, 2, 2, 3, 3), listOf(0, 1, 2, 3, 4, 50).map(::heatLevel))
    }

    @Test
    fun sourcesAreGroupedAndSorted() {
        val words = listOf(
            word("2026-12-01T10:00", source = "dracula"),
            word("2026-12-02T10:00", source = "Dracula "),
            word("2026-12-03T10:00", source = "Dracula", type = SourceType.VIDEO),
            word("2026-12-03T10:00", source = "Middlemarch"),
            word("2026-12-03T10:00"),
            word("2026-12-03T10:00", type = SourceType.PODCAST),
        ) + ('a'..'f').map { word("2026-12-03T10:00", source = "Zine $it", type = SourceType.ARTICLE) }
        val stats = stats(words, "2026-12-23T12:00")
        assertEquals(5, stats.topSources.size)
        assertEquals(listOf("Dracula" to 2, "Dracula" to 1, "Middlemarch" to 1), stats.topSources.take(3).map { it.title to it.count })
        assertEquals(
            listOf(SourceType.ARTICLE to 6, SourceType.BOOK to 4, SourceType.VIDEO to 1, SourceType.PODCAST to 1),
            stats.types,
        )
    }

    @Test
    fun untitledBookCountsAsBook() {
        val stats = stats(listOf(word("2026-12-03T10:00", source = "", type = SourceType.BOOK)), "2026-12-23T12:00")
        assertEquals(listOf(SourceType.BOOK to 1), stats.types)
        assertTrue(stats.topSources.isEmpty())
    }
}
