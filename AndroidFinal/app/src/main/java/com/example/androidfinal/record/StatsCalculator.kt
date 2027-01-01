package com.example.androidfinal.record

import java.util.Calendar
import java.util.TimeZone

/** 按自然日 / 周 / 月 / 年汇总专注记录。 */
object StatsCalculator {
    /** 汇总生成统计页所需数据。 */
    fun summarize(
        records: List<FocusRecord>,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        recentLimit: Int = 10
    ): StatsSummary {
        val todayStart = startOfDay(nowMs, timeZone)
        val todayEnd = addDays(todayStart, 1, timeZone)
        val weekStart = startOfWeek(nowMs, timeZone)
        val weekEnd = addDays(weekStart, 7, timeZone)
        val monthStart = startOfMonth(nowMs, timeZone)
        val daysInMonth = daysInMonth(nowMs, timeZone)
        val monthEnd = addDays(monthStart, daysInMonth, timeZone)
        val yearStart = startOfYear(nowMs, timeZone)
        val yearEnd = addMonths(yearStart, 12, timeZone)
        var todayCount = 0
        var todayFocus = 0L
        var weekCount = 0
        var weekFocus = 0L
        var monthCount = 0
        var monthFocus = 0L
        var yearCount = 0
        var yearFocus = 0L
        val weekCounts = IntArray(7)
        val weekFocuses = LongArray(7)
        val monthCounts = IntArray(daysInMonth)
        val monthFocuses = LongArray(daysInMonth)
        val yearCounts = IntArray(12)
        val yearFocuses = LongArray(12)
        val weekIndexByDay = HashMap<Long, Int>(7)
        for (i in 0 until 7) weekIndexByDay[addDays(weekStart, i, timeZone)] = i
        val monthIndexByDay = HashMap<Long, Int>(daysInMonth)
        for (i in 0 until daysInMonth) monthIndexByDay[addDays(monthStart, i, timeZone)] = i
        val yearIndexByMonth = HashMap<Long, Int>(12)
        for (i in 0 until 12) yearIndexByMonth[addMonths(yearStart, i, timeZone)] = i
        val weekShares = LinkedHashMap<Long?, TaskShareAccumulator>()
        val monthShares = LinkedHashMap<Long?, TaskShareAccumulator>()
        val yearShares = LinkedHashMap<Long?, TaskShareAccumulator>()
        val daysWithRecords = HashSet<Long>()
        for (record in records) {
            val finishedAt = record.finishedAt
            val dayStart = startOfDay(finishedAt, timeZone)
            daysWithRecords += dayStart
            if (finishedAt >= todayStart && finishedAt < todayEnd) {
                todayCount++
                todayFocus += record.durationMs
            }
            if (finishedAt >= weekStart && finishedAt < weekEnd) {
                weekCount++
                weekFocus += record.durationMs
                weekIndexByDay[dayStart]?.let { index ->
                    weekCounts[index]++
                    weekFocuses[index] += record.durationMs
                }
                weekShares.getOrPut(record.taskId) { TaskShareAccumulator() }
                    .add(record.durationMs)
            }
            if (finishedAt >= monthStart && finishedAt < monthEnd) {
                monthCount++
                monthFocus += record.durationMs
                monthIndexByDay[dayStart]?.let { index ->
                    monthCounts[index]++
                    monthFocuses[index] += record.durationMs
                }
                monthShares.getOrPut(record.taskId) { TaskShareAccumulator() }
                    .add(record.durationMs)
            }
            if (finishedAt >= yearStart && finishedAt < yearEnd) {
                yearCount++
                yearFocus += record.durationMs
                yearIndexByMonth[startOfMonth(finishedAt, timeZone)]?.let { index ->
                    yearCounts[index]++
                    yearFocuses[index] += record.durationMs
                }
                yearShares.getOrPut(record.taskId) { TaskShareAccumulator() }
                    .add(record.durationMs)
            }
        }
        return StatsSummary(
            today = PeriodStats(todayCount, todayFocus),
            week = PeriodStats(weekCount, weekFocus),
            month = PeriodStats(monthCount, monthFocus),
            year = PeriodStats(yearCount, yearFocus),
            streakDays = streakDays(daysWithRecords, todayStart, timeZone),
            weekBuckets = buildDayBuckets(weekStart, 7, weekCounts, weekFocuses, timeZone),
            monthBuckets = buildDayBuckets(
                monthStart, daysInMonth, monthCounts, monthFocuses, timeZone
            ),
            yearBuckets = buildMonthBuckets(yearStart, yearCounts, yearFocuses, timeZone),
            weekTaskShares = toTaskShares(weekShares),
            monthTaskShares = toTaskShares(monthShares),
            yearTaskShares = toTaskShares(yearShares),
            recentRecords = records
                .sortedWith(
                    compareByDescending<FocusRecord> { it.finishedAt }
                        .thenByDescending { it.id }
                )
                .take(recentLimit.coerceAtLeast(0))
        )
    }

    /** 当地当天 0 点的时间戳。 */
    fun startOfDay(ms: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = calendarAt(ms, timeZone)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /** 所在自然周周一 0 点的时间戳。 */
    fun startOfWeek(ms: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = calendarAt(ms, timeZone)
        val daysSinceMonday = (calendar.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        calendar.add(Calendar.DAY_OF_MONTH, -daysSinceMonday)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /** 所在自然月 1 号 0 点的时间戳。 */
    fun startOfMonth(ms: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = calendarAt(ms, timeZone)
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /** 所在自然年 1 月 1 日 0 点的时间戳。 */
    fun startOfYear(ms: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = calendarAt(ms, timeZone)
        calendar.set(Calendar.DAY_OF_YEAR, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /** 生成某年某月的日历数据。 */
    fun calendarMonth(
        records: List<FocusRecord>,
        year: Int,
        month: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): CalendarMonth {
        val calendar = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthStart = calendar.timeInMillis
        val daysCount = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val leadingBlanks = (calendar.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        val monthEnd = addDays(monthStart, daysCount, timeZone)
        val counts = IntArray(daysCount)
        val focuses = LongArray(daysCount)
        val indexByDay = HashMap<Long, Int>(daysCount)
        for (i in 0 until daysCount) indexByDay[addDays(monthStart, i, timeZone)] = i
        for (record in records) {
            if (record.finishedAt >= monthStart && record.finishedAt < monthEnd) {
                indexByDay[startOfDay(record.finishedAt, timeZone)]?.let { index ->
                    counts[index]++
                    focuses[index] += record.durationMs
                }
            }
        }
        val days = List(daysCount) { index ->
            CalendarDay(
                dayStartMs = addDays(monthStart, index, timeZone),
                dayOfMonth = index + 1,
                count = counts[index],
                focusMs = focuses[index]
            )
        }
        return CalendarMonth(
            monthStartMs = monthStart,
            year = year,
            month = month,
            daysInMonth = daysCount,
            leadingBlanks = leadingBlanks,
            days = days
        )
    }

    /** 某一天的专注记录，按完成时间倒序。 */
    fun recordsOnDay(
        records: List<FocusRecord>,
        dayStartMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<FocusRecord> {
        val dayEnd = addDays(dayStartMs, 1, timeZone)
        return records
            .filter { it.finishedAt >= dayStartMs && it.finishedAt < dayEnd }
            .sortedWith(
                compareByDescending<FocusRecord> { it.finishedAt }
                    .thenByDescending { it.id }
            )
    }

    private fun daysInMonth(ms: Long, timeZone: TimeZone): Int =
        calendarAt(ms, timeZone).getActualMaximum(Calendar.DAY_OF_MONTH)

    private fun addDays(dayStartMs: Long, days: Int, timeZone: TimeZone): Long {
        val calendar = calendarAt(dayStartMs, timeZone)
        calendar.add(Calendar.DAY_OF_MONTH, days)
        return calendar.timeInMillis
    }

    private fun addMonths(monthStartMs: Long, months: Int, timeZone: TimeZone): Long {
        val calendar = calendarAt(monthStartMs, timeZone)
        calendar.add(Calendar.MONTH, months)
        return calendar.timeInMillis
    }

    private fun streakDays(
        daysWithRecords: Set<Long>,
        todayStart: Long,
        timeZone: TimeZone
    ): Int {
        val yesterdayStart = addDays(todayStart, -1, timeZone)
        var cursor = when {
            daysWithRecords.contains(todayStart) -> todayStart
            daysWithRecords.contains(yesterdayStart) -> yesterdayStart
            else -> return 0
        }
        var streak = 0
        while (daysWithRecords.contains(cursor)) {
            streak++
            cursor = addDays(cursor, -1, timeZone)
        }
        return streak
    }

    private fun buildDayBuckets(
        rangeStart: Long,
        dayCount: Int,
        counts: IntArray,
        focuses: LongArray,
        timeZone: TimeZone
    ): List<DayBucket> = List(dayCount) { index ->
        DayBucket(
            dayStartMs = addDays(rangeStart, index, timeZone),
            count = counts[index],
            focusMs = focuses[index]
        )
    }

    private fun buildMonthBuckets(
        yearStart: Long,
        counts: IntArray,
        focuses: LongArray,
        timeZone: TimeZone
    ): List<MonthBucket> = List(12) { index ->
        MonthBucket(
            monthStartMs = addMonths(yearStart, index, timeZone),
            count = counts[index],
            focusMs = focuses[index]
        )
    }

    private fun toTaskShares(accumulators: Map<Long?, TaskShareAccumulator>): List<TaskShare> =
        accumulators
            .map { (taskId, acc) -> TaskShare(taskId, acc.count, acc.focusMs) }
            .sortedWith(
                compareByDescending<TaskShare> { it.focusMs }
                    .thenByDescending { it.count }
                    .thenBy { it.taskId ?: Long.MAX_VALUE }
            )

    private fun calendarAt(ms: Long, timeZone: TimeZone): Calendar =
        Calendar.getInstance(timeZone).apply { timeInMillis = ms }

    private class TaskShareAccumulator {
        var count: Int = 0
        var focusMs: Long = 0L
        fun add(durationMs: Long) {
            count++
            focusMs += durationMs
        }
    }
}
