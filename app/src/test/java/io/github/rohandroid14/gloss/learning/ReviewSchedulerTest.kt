package io.github.rohandroid14.gloss.learning

import io.github.rohandroid14.gloss.domain.LearningState
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.domain.ReviewScheduler
import io.github.rohandroid14.gloss.domain.Schedule
import io.github.rohandroid14.gloss.domain.gapLabel
import io.github.rohandroid14.gloss.domain.returnLabel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewSchedulerTest {
    private val london = ZoneId.of("Europe/London")

    private fun at(text: String, zone: ZoneId = london) =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun day(time: Long, zone: ZoneId = london): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    private fun next(schedule: Schedule, rating: Rating, now: Long, zone: ZoneId = london) =
        ReviewScheduler.next(schedule, rating, now, zone)

    /** A word last reviewed [gap] days before it fell due on [dueDay]. */
    private fun known(gap: Int, dueDay: String = "2026-06-10", ease: Double = 2.5) = Schedule(
        dueAt = at("${dueDay}T00:00"),
        intervalDays = gap,
        ease = ease,
        repetitions = 2,
        lastReviewedAt = at("${LocalDate.parse(dueDay).minusDays(gap.toLong())}T18:00"),
    )

    @Test
    fun newWordGetsTheApprovedGaps() {
        val now = at("2026-06-10T21:40")
        val new = Schedule(dueAt = now)

        assertEquals(listOf(0, 1, 4, 9), Rating.entries.map { next(new, it, now).intervalDays })
        assertEquals(
            mapOf(Rating.AGAIN to "10 min", Rating.HARD to "1 day", Rating.GOOD to "4 days", Rating.EASY to "9 days"),
            ReviewScheduler.preview(new, now, london),
        )
        assertEquals(LearningState.NEW, new.state)
        assertEquals(LearningState.LEARNING, next(new, Rating.AGAIN, now).state)
    }

    @Test
    fun dueAtTheStartOfTheLocalDay() {
        val good = next(Schedule(dueAt = 0), Rating.GOOD, at("2026-06-10T21:40"))
        assertEquals(at("2026-06-14T00:00"), good.dueAt)

        val lateEvening = next(Schedule(dueAt = 0), Rating.HARD, at("2026-06-10T23:59"))
        val afterMidnight = next(Schedule(dueAt = 0), Rating.HARD, at("2026-06-11T00:00"))
        assertEquals(at("2026-06-11T00:00"), lateEvening.dueAt)
        assertEquals(at("2026-06-12T00:00"), afterMidnight.dueAt)
    }

    @Test
    fun usesThePhonesTimeZoneByDefault() {
        val before = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            val tokyo = ZoneId.of("Asia/Tokyo")
            val due = ReviewScheduler.next(Schedule(dueAt = 0), Rating.HARD, at("2026-06-10T21:40", tokyo)).dueAt
            assertEquals(at("2026-06-11T00:00", tokyo), due)
        } finally {
            TimeZone.setDefault(before)
        }
    }

    @Test
    fun againReturnsInTenMinutesAndShortensTheGap() {
        val now = at("2026-06-10T09:00")
        val again = next(known(40), Rating.AGAIN, now)

        assertEquals(now + 600_000, again.dueAt)
        assertEquals(10, again.intervalDays)
        assertEquals(1, again.lapses)
        assertEquals(0, again.repetitions)
        assertEquals(2.3, again.ease, 1e-9)
        assertEquals(LearningState.LEARNING, again.state)

        // Forgetting a very well known word still makes it one to learn.
        val afterYear = next(known(365), Rating.AGAIN, now)
        assertEquals(14, afterYear.intervalDays)
        assertEquals(LearningState.LEARNING, afterYear.state)
    }

    @Test
    fun missingAWordTwiceInARowIsPunishedOnce() {
        val now = at("2026-06-10T09:00")
        val once = next(known(40), Rating.AGAIN, now)
        val twice = next(once, Rating.AGAIN, now + 60_000)

        assertEquals(once.intervalDays, twice.intervalDays)
        assertEquals(once.ease, twice.ease, 0.0)
        assertEquals(2, twice.lapses)
        assertEquals(now + 660_000, twice.dueAt)
    }

    @Test
    fun relearnedWordContinuesFromItsShortenedGap() {
        val now = at("2026-06-10T09:00")
        val again = next(known(40), Rating.AGAIN, now)
        // It usually returns within the session, before its ten minutes are over.
        val soon = now + 120_000

        assertEquals(listOf(10, 11, 12), listOf(Rating.HARD, Rating.GOOD, Rating.EASY).map { next(again, it, soon).intervalDays })
        val lapsedEarly = next(known(3), Rating.AGAIN, now)
        assertEquals(listOf(1, 4, 9), listOf(Rating.HARD, Rating.GOOD, Rating.EASY).map { next(lapsedEarly, it, soon).intervalDays })
    }

    @Test
    fun gapsGrowWithEase() {
        val now = at("2026-06-10T12:00")
        assertEquals(listOf(12, 25, 33), listOf(Rating.HARD, Rating.GOOD, Rating.EASY).map { next(known(10), it, now).intervalDays })
        assertTrue(next(known(10, ease = 1.5), Rating.GOOD, now).intervalDays < next(known(10), Rating.GOOD, now).intervalDays)
        assertEquals(2.35, next(known(10), Rating.HARD, now).ease, 1e-9)
        assertEquals(2.5, next(known(10), Rating.GOOD, now).ease, 1e-9)
        assertEquals(2.65, next(known(10), Rating.EASY, now).ease, 1e-9)
    }

    @Test
    fun memorizedAfterAFewGoodReviews() {
        var now = at("2026-01-05T20:00")
        var schedule = Schedule(dueAt = now)
        val gaps = mutableListOf<Int>()
        while (schedule.state != LearningState.MEMORIZED) {
            schedule = next(schedule, Rating.GOOD, now)
            gaps += schedule.intervalDays
            now = schedule.dueAt + 3_600_000
        }
        assertEquals(listOf(4, 10, 25), gaps)
    }

    @Test
    fun orderAndMinimumsHoldForEveryDueWord() {
        val random = Random(7)
        repeat(20_000) {
            val gap = random.nextInt(0, 366)
            val schedule = known(gap, ease = random.nextDouble(1.0, 4.0)).copy(repetitions = random.nextInt(0, 9))
            val now = schedule.dueAt + random.nextLong(0, 86_400_000L * 500)
            val (hard, good, easy) =
                listOf(Rating.HARD, Rating.GOOD, Rating.EASY).map { next(schedule, it, now) }
            val label = "$schedule at $now"

            assertTrue(label, hard.intervalDays < good.intervalDays && good.intervalDays < easy.intervalDays)
            assertTrue(label, hard.intervalDays >= 1 && easy.intervalDays <= ReviewScheduler.MAX_DAYS)
            // At the one-year limit there is no room left to grow.
            if (gap < ReviewScheduler.MAX_DAYS - 2) {
                assertTrue(label, hard.intervalDays >= gap && good.intervalDays > gap && easy.intervalDays > gap)
            }
            Rating.entries.map { next(schedule, it, now) }.forEach {
                assertTrue(label, it.ease >= ReviewScheduler.MIN_EASE)
                assertTrue(label, it.dueAt > now)
                assertEquals(label, now, it.lastReviewedAt)
            }
            assertEquals(label, day(now).plusDays(good.intervalDays.toLong()), day(good.dueAt))
        }
    }

    @Test
    fun easeNeverFallsBelowItsMinimum() {
        var now = at("2026-01-05T20:00")
        var schedule = Schedule(dueAt = now)
        repeat(60) {
            schedule = next(schedule, if (it % 2 == 0) Rating.HARD else Rating.AGAIN, now)
            now = schedule.dueAt
        }
        assertEquals(ReviewScheduler.MIN_EASE, schedule.ease, 0.0)
        assertEquals(30, schedule.lapses)
    }

    @Test
    fun lateReviewGetsLimitedCredit() {
        val onTime = next(known(10), Rating.GOOD, at("2026-06-10T12:00")).intervalDays
        val late = next(known(10), Rating.GOOD, at("2026-06-16T12:00")).intervalDays
        val yearLate = next(known(10), Rating.GOOD, at("2027-06-10T12:00")).intervalDays

        assertEquals(25, onTime)
        assertEquals(33, late)
        assertEquals(38, yearLate)
        assertEquals(12, next(known(10), Rating.HARD, at("2027-06-10T12:00")).intervalDays)
    }

    @Test
    fun repeatingEarlyDoesNotInflateTheGap() {
        val reviewed = at("2026-06-10T12:00")
        var schedule = next(known(10), Rating.GOOD, reviewed)
        assertEquals(25, schedule.intervalDays)
        repeat(20) { schedule = next(schedule, Rating.EASY, reviewed + it * 60_000L) }
        assertEquals(25, schedule.intervalDays)
        assertEquals(at("2026-07-05T00:00"), schedule.dueAt)
    }

    @Test
    fun clockGoingBackwardsNeitherShortensNorInflates() {
        val schedule = next(known(10), Rating.GOOD, at("2026-06-10T12:00"))
        val now = at("2025-03-01T12:00")
        Rating.entries.filter { it != Rating.AGAIN }.forEach { rating ->
            val result = next(schedule, rating, now)
            assertEquals(25, result.intervalDays)
            assertEquals(at("2025-03-26T00:00"), result.dueAt)
        }
        assertEquals(now + 600_000, next(schedule, Rating.AGAIN, now).dueAt)
    }

    @Test
    fun wordReviewedUnderAWrongClockIsNotLost() {
        val now = at("2026-06-10T12:00")
        val wrong = next(Schedule(dueAt = now), Rating.HARD, at("2026-09-01T12:00"))
        assertTrue(wrong.isDue(now))
        assertTrue(Schedule(dueAt = at("2036-06-10T12:00")).isDue(now))

        val longest = next(known(365), Rating.EASY, now)
        assertFalse(longest.isDue(now))
        assertFalse(next(Schedule(dueAt = now), Rating.AGAIN, now).isDue(now))
        assertTrue(longest.isDue(longest.dueAt))
        // Flying west can put the last review a few hours ahead of a corrected clock.
        assertFalse(next(known(10), Rating.GOOD, now + 3_600_000).isDue(now))
    }

    @Test
    fun daylightSavingChangesKeepWholeDays() {
        // London's clocks go forward on 29 March 2026 and back on 25 October 2026.
        listOf("2026-03-28T23:30" to "2026-03-29", "2026-10-24T23:30" to "2026-10-25").forEach { (time, tomorrow) ->
            val due = next(Schedule(dueAt = 0), Rating.HARD, at(time)).dueAt
            assertEquals(at("${tomorrow}T00:00"), due)
            val following = next(Schedule(dueAt = 0), Rating.HARD, due).dueAt
            assertEquals(LocalDate.parse(tomorrow).plusDays(1), day(following))
        }
        // In Santiago the day of the change starts at 01:00, because midnight does not exist.
        val santiago = ZoneId.of("America/Santiago")
        val due = next(Schedule(dueAt = 0), Rating.HARD, at("2026-09-05T20:00", santiago), santiago).dueAt
        assertEquals(LocalDateTime.parse("2026-09-06T01:00"), Instant.ofEpochMilli(due).atZone(santiago).toLocalDateTime())
    }

    @Test
    fun labelsReadNaturally() {
        assertEquals(
            listOf("1 day", "4 days", "20 days", "3 weeks", "4 weeks", "8 weeks", "2 months", "11 months", "1 year", "1 year"),
            listOf(1, 4, 20, 21, 25, 59, 60, 334, 345, 365).map(::gapLabel),
        )
        val now = at("2026-06-10T21:40")
        assertEquals("now", returnLabel(now - 5, now, london))
        assertEquals("in 1 min", returnLabel(now + 1, now, london))
        assertEquals("in 10 min", returnLabel(now + 600_000, now, london))
        assertEquals("later today", returnLabel(at("2026-06-10T23:00"), now, london))
        assertEquals("tomorrow", returnLabel(at("2026-06-11T00:00"), now, london))
        assertEquals("in 4 days", returnLabel(at("2026-06-14T00:00"), now, london))
        assertEquals("in 3 weeks", returnLabel(at("2026-07-03T00:00"), now, london))
        assertEquals("in 10 min", returnLabel(at("2026-06-11T00:05"), at("2026-06-10T23:55"), london))
    }
}
