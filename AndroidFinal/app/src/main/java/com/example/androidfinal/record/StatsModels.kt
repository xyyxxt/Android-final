package com.example.androidfinal.record

/** 某时间段的番茄数与专注时长。 */
data class PeriodStats(
    val pomodoroCount: Int = 0,
    val totalFocusMs: Long = 0L
)

/** 一天的专注统计（周/月柱状图数据）。 */
data class DayBucket(
    val dayStartMs: Long,
    val count: Int = 0,
    val focusMs: Long = 0L
)

/** 一个月的专注统计（年柱状图数据）。 */
data class MonthBucket(
    val monthStartMs: Long,
    val count: Int = 0,
    val focusMs: Long = 0L
)

/** 按任务分组的专注占比。 */
data class TaskShare(
    val taskId: Long?,
    val count: Int,
    val focusMs: Long
)

/** 日历中某一天的专注数据。 */
data class CalendarDay(
    val dayStartMs: Long,
    val dayOfMonth: Int,
    val count: Int = 0,
    val focusMs: Long = 0L
)

/** 某个月的日历数据。 */
data class CalendarMonth(
    val monthStartMs: Long,
    val year: Int,
    val month: Int,
    val daysInMonth: Int,
    val leadingBlanks: Int,
    val days: List<CalendarDay> = emptyList()
)

/** 统计页展示所需的全部数据。 */
data class StatsSummary(
    val today: PeriodStats = PeriodStats(),
    val week: PeriodStats = PeriodStats(),
    val month: PeriodStats = PeriodStats(),
    val year: PeriodStats = PeriodStats(),
    val streakDays: Int = 0,
    val weekBuckets: List<DayBucket> = emptyList(),
    val monthBuckets: List<DayBucket> = emptyList(),
    val yearBuckets: List<MonthBucket> = emptyList(),
    val weekTaskShares: List<TaskShare> = emptyList(),
    val monthTaskShares: List<TaskShare> = emptyList(),
    val yearTaskShares: List<TaskShare> = emptyList(),
    val recentRecords: List<FocusRecord> = emptyList()
)
