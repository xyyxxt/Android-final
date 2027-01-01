package com.example.androidfinal.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** 统计计算的单元测试。 */
class StatsCalculatorTest {

    private val shanghai: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    private fun ts(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
        millis: Int = 0
    ): Long = tsIn(shanghai, year, month, day, hour, minute, second, millis)

    private fun tsIn(
        tz: TimeZone,
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
        millis: Int = 0
    ): Long = Calendar.getInstance(tz).apply {
        clear()
        set(year, month - 1, day, hour, minute, second)
        set(Calendar.MILLISECOND, millis)
    }.timeInMillis

    private fun record(
        finishedAt: Long,
        durationMs: Long = 25 * MIN,
        taskId: Long? = null,
        id: Long = 0L
    ) = FocusRecord(id = id, durationMs = durationMs, taskId = taskId, finishedAt = finishedAt)

    private val now: Long = ts(2027, 1, 1, 12, 0)

    @Test
    fun `today counts only records within the natural day`() {
        val records = listOf(
            record(ts(2026, 12, 31, 23, 59, 59, 999)),
            record(ts(2027, 1, 1, 0, 0, 0, 0)),
            record(ts(2027, 1, 1, 23, 59, 59, 999))
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertEquals(2, summary.today.pomodoroCount)
        assertEquals(50 * MIN, summary.today.totalFocusMs)
        assertEquals(3, summary.week.pomodoroCount)
        assertEquals(2, summary.month.pomodoroCount)
        assertEquals(50 * MIN, summary.month.totalFocusMs)
    }

    @Test
    fun `week starts on monday and ends on sunday`() {
        val records = listOf(
            record(ts(2026, 12, 27, 23, 59, 59, 999)),
            record(ts(2026, 12, 28, 0, 0, 0, 0)),
            record(ts(2027, 1, 3, 23, 59, 59, 999)),
            record(ts(2027, 1, 4, 0, 0, 0, 0))
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertEquals(2, summary.week.pomodoroCount)
        assertEquals(50 * MIN, summary.week.totalFocusMs)
    }

    @Test
    fun `month uses natural month boundaries and has one bucket per day`() {
        val current = ts(2027, 1, 15, 10, 0)
        val records = listOf(
            record(ts(2026, 12, 31, 23, 59, 59, 999)),
            record(ts(2027, 1, 1, 0, 0, 0, 0)),
            record(ts(2027, 1, 31, 23, 59, 59, 999)),
            record(ts(2027, 2, 1, 0, 0, 0, 0))
        )
        val summary = StatsCalculator.summarize(records, current, shanghai)

        assertEquals(2, summary.month.pomodoroCount)
        assertEquals(50 * MIN, summary.month.totalFocusMs)
        assertEquals(31, summary.monthBuckets.size)
        assertEquals(ts(2027, 1, 1), summary.monthBuckets.first().dayStartMs)
        assertEquals(ts(2027, 1, 31), summary.monthBuckets.last().dayStartMs)
    }

    @Test
    fun `week buckets map records to weekday indexes`() {
        val records = listOf(
            record(ts(2026, 12, 28, 9, 0), durationMs = 30 * MIN),
            record(ts(2026, 12, 31, 9, 0)),
            record(ts(2027, 1, 1, 9, 0)),
            record(ts(2027, 1, 1, 15, 0))
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertEquals(7, summary.weekBuckets.size)
        assertEquals(ts(2026, 12, 28), summary.weekBuckets[0].dayStartMs)
        assertEquals(1, summary.weekBuckets[0].count)
        assertEquals(30 * MIN, summary.weekBuckets[0].focusMs)
        assertEquals(0, summary.weekBuckets[1].count)
        assertEquals(1, summary.weekBuckets[3].count)
        assertEquals(2, summary.weekBuckets[4].count)
        assertEquals(50 * MIN, summary.weekBuckets[4].focusMs)
        assertEquals(0, summary.weekBuckets[6].count)
        assertEquals(summary.week.pomodoroCount, summary.weekBuckets.sumOf { it.count })
        assertEquals(summary.week.totalFocusMs, summary.weekBuckets.sumOf { it.focusMs })
    }

    @Test
    fun `streak counts consecutive days ending today`() {
        val records = listOf(
            record(ts(2026, 12, 30, 9, 0)),
            record(ts(2026, 12, 31, 9, 0)),
            record(ts(2027, 1, 1, 9, 0)),
            record(ts(2027, 1, 1, 10, 0))
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertEquals(3, summary.streakDays)
    }

    @Test
    fun `streak continues from yesterday when today has no record yet`() {
        val records = listOf(
            record(ts(2026, 12, 30, 9, 0)),
            record(ts(2026, 12, 31, 9, 0))
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertEquals(2, summary.streakDays)
    }

    @Test
    fun `streak breaks on a missing day`() {
        val records = listOf(
            record(ts(2026, 12, 29, 9, 0)),
            record(ts(2026, 12, 31, 9, 0)),
            record(ts(2027, 1, 1, 9, 0))
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertEquals(2, summary.streakDays)
    }

    @Test
    fun `streak is zero when neither today nor yesterday has a record`() {
        val records = listOf(
            record(ts(2026, 12, 30, 9, 0))
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertEquals(0, summary.streakDays)
    }

    @Test
    fun `task shares group by task and sort by focus time`() {
        val records = listOf(
            record(ts(2027, 1, 1, 9, 0), taskId = 1),
            record(ts(2027, 1, 1, 10, 0), taskId = 1),
            record(ts(2027, 1, 1, 11, 0), durationMs = 50 * MIN, taskId = 2),
            record(ts(2027, 1, 1, 12, 0), taskId = null)
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)
        val shares = summary.weekTaskShares

        assertEquals(3, shares.size)
        assertEquals(1L, shares[0].taskId)
        assertEquals(2, shares[0].count)
        assertEquals(50 * MIN, shares[0].focusMs)
        assertEquals(2L, shares[1].taskId)
        assertEquals(1, shares[1].count)
        assertEquals(50 * MIN, shares[1].focusMs)
        assertEquals(null, shares[2].taskId)
        assertEquals(1, shares[2].count)
        assertEquals(25 * MIN, shares[2].focusMs)
    }

    @Test
    fun `week and month task shares use their own ranges`() {
        val records = listOf(
            record(ts(2026, 12, 29, 9, 0), taskId = 99),
            record(ts(2027, 1, 1, 9, 0), taskId = 1)
        )
        val summary = StatsCalculator.summarize(records, now, shanghai)

        assertTrue(summary.weekTaskShares.any { it.taskId == 99L })
        assertTrue(summary.weekTaskShares.any { it.taskId == 1L })
        assertTrue(summary.monthTaskShares.none { it.taskId == 99L })
        assertTrue(summary.monthTaskShares.any { it.taskId == 1L })
    }

    @Test
    fun `recent records are sorted newest first and limited`() {
        val records = (0 until 12).map { index ->
            record(
                finishedAt = ts(2027, 1, 1, 8, index),
                id = (index + 1).toLong()
            )
        }
        val summary = StatsCalculator.summarize(records, now, shanghai, recentLimit = 10)

        assertEquals(10, summary.recentRecords.size)
        assertEquals(ts(2027, 1, 1, 8, 11), summary.recentRecords.first().finishedAt)
        assertEquals(ts(2027, 1, 1, 8, 2), summary.recentRecords.last().finishedAt)
    }

    @Test
    fun `empty records yield zeros and full buckets`() {
        val summary = StatsCalculator.summarize(emptyList(), now, shanghai)

        assertEquals(0, summary.today.pomodoroCount)
        assertEquals(0L, summary.week.totalFocusMs)
        assertEquals(0, summary.month.pomodoroCount)
        assertEquals(0, summary.streakDays)
        assertEquals(7, summary.weekBuckets.size)
        assertEquals(31, summary.monthBuckets.size)
        assertTrue(summary.weekTaskShares.isEmpty())
        assertTrue(summary.monthTaskShares.isEmpty())
        assertTrue(summary.recentRecords.isEmpty())
    }

    @Test
    fun `week buckets stay aligned across daylight saving time`() {
        val newYork = TimeZone.getTimeZone("America/New_York")
        val current = tsIn(newYork, 2027, 3, 14, 18, 0)
        val records = listOf(
            record(tsIn(newYork, 2027, 3, 14, 12, 0))
        )
        val summary = StatsCalculator.summarize(records, current, newYork)

        assertEquals(7, summary.weekBuckets.size)
        assertEquals(tsIn(newYork, 2027, 3, 8), summary.weekBuckets[0].dayStartMs)
        assertEquals(tsIn(newYork, 2027, 3, 14), summary.weekBuckets[6].dayStartMs)
        assertEquals(1, summary.weekBuckets[6].count)
        assertEquals(25 * MIN, summary.weekBuckets[6].focusMs)
        assertEquals(1, summary.week.pomodoroCount)
    }

    @Test
    fun `year counts only records within the natural year and has 12 month buckets`() {
        val current = ts(2027, 6, 15, 10, 0)
        val records = listOf(
            record(ts(2026, 12, 31, 23, 59, 59, 999)),
            record(ts(2027, 1, 1, 0, 0, 0, 0)),
            record(ts(2027, 12, 31, 23, 59, 59, 999)),
            record(ts(2028, 1, 1, 0, 0, 0, 0))
        )
        val summary = StatsCalculator.summarize(records, current, shanghai)

        assertEquals(2, summary.year.pomodoroCount)
        assertEquals(50 * MIN, summary.year.totalFocusMs)
        assertEquals(12, summary.yearBuckets.size)
        assertEquals(ts(2027, 1, 1), summary.yearBuckets[0].monthStartMs)
        assertEquals(1, summary.yearBuckets[0].count)
        assertEquals(ts(2027, 12, 1), summary.yearBuckets[11].monthStartMs)
        assertEquals(1, summary.yearBuckets[11].count)
        assertEquals(0, summary.yearBuckets[5].count)
        assertEquals(summary.year.pomodoroCount, summary.yearBuckets.sumOf { it.count })
        assertEquals(summary.year.totalFocusMs, summary.yearBuckets.sumOf { it.focusMs })
    }

    @Test
    fun `year task shares use the year range`() {
        val current = ts(2027, 6, 15, 10, 0)
        val records = listOf(
            record(ts(2026, 12, 31, 23, 0), taskId = 7),
            record(ts(2027, 2, 10, 9, 0), taskId = 1),
            record(ts(2027, 3, 5, 9, 0), taskId = 1),
            record(ts(2027, 11, 11, 9, 0), taskId = 2)
        )
        val summary = StatsCalculator.summarize(records, current, shanghai)
        val shares = summary.yearTaskShares

        assertEquals(2, shares.size)
        assertEquals(1L, shares[0].taskId)
        assertEquals(2, shares[0].count)
        assertEquals(50 * MIN, shares[0].focusMs)
        assertEquals(2L, shares[1].taskId)
        assertEquals(1, shares[1].count)
        assertEquals(25 * MIN, shares[1].focusMs)
        assertTrue(shares.none { it.taskId == 7L })
    }

    @Test
    fun `calendar month lays out days with monday based offset`() {
        val records = listOf(
            record(ts(2027, 1, 1, 9, 0)),
            record(ts(2027, 1, 1, 15, 0)),
            record(ts(2027, 1, 15, 9, 0))
        )
        val january = StatsCalculator.calendarMonth(records, 2027, 1, shanghai)

        assertEquals(2027, january.year)
        assertEquals(1, january.month)
        assertEquals(4, january.leadingBlanks)
        assertEquals(31, january.daysInMonth)
        assertEquals(31, january.days.size)
        assertEquals(ts(2027, 1, 1), january.monthStartMs)
        assertEquals(1, january.days[0].dayOfMonth)
        assertEquals(ts(2027, 1, 1), january.days[0].dayStartMs)
        assertEquals(2, january.days[0].count)
        assertEquals(50 * MIN, january.days[0].focusMs)
        assertEquals(1, january.days[14].count)
        assertEquals(ts(2027, 1, 31), january.days[30].dayStartMs)

        val february = StatsCalculator.calendarMonth(records, 2027, 2, shanghai)
        assertEquals(0, february.leadingBlanks)
        assertEquals(28, february.daysInMonth)
        assertEquals(0, february.days.sumOf { it.count })
    }

    @Test
    fun `calendar month respects month boundaries`() {
        val records = listOf(
            record(ts(2026, 12, 31, 23, 59, 59, 999)),
            record(ts(2027, 1, 1, 0, 0, 0, 0)),
            record(ts(2027, 1, 31, 23, 59, 59, 999)),
            record(ts(2027, 2, 1, 0, 0, 0, 0))
        )
        val january = StatsCalculator.calendarMonth(records, 2027, 1, shanghai)

        assertEquals(2, january.days.sumOf { it.count })
        assertEquals(50 * MIN, january.days.sumOf { it.focusMs })
        assertEquals(1, january.days[0].count)
        assertEquals(1, january.days[30].count)
    }

    @Test
    fun `records of a day only include that natural day sorted newest first`() {
        val records = listOf(
            record(ts(2026, 12, 31, 23, 59, 59, 999), id = 1),
            record(ts(2027, 1, 1, 0, 0, 0, 0), id = 2),
            record(ts(2027, 1, 1, 12, 0, 0, 0), id = 3),
            record(ts(2027, 1, 1, 23, 59, 59, 999), id = 4),
            record(ts(2027, 1, 2, 0, 0, 0, 0), id = 5)
        )
        val dayRecords = StatsCalculator.recordsOnDay(records, ts(2027, 1, 1), shanghai)

        assertEquals(3, dayRecords.size)
        assertEquals(listOf(4L, 3L, 2L), dayRecords.map { it.id })
    }

    private companion object {
        const val MIN = 60_000L
    }
}
