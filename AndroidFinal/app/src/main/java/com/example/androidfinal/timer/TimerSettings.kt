package com.example.androidfinal.timer

/** 三档时长与提醒开关。时长单位为分钟，范围 1..120。 */
data class TimerSettings(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true
) {
    fun durationOf(phase: TimerPhase): Long = when (phase) {
        TimerPhase.FOCUS -> focusMinutes
        TimerPhase.SHORT_BREAK -> shortBreakMinutes
        TimerPhase.LONG_BREAK -> longBreakMinutes
    } * 60_000L

    companion object {
        const val MIN_MINUTES = 1
        const val MAX_MINUTES = 120

        fun clampMinutes(value: Int): Int = value.coerceIn(MIN_MINUTES, MAX_MINUTES)
    }
}
