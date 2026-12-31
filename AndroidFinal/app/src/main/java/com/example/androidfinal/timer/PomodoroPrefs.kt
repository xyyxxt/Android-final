package com.example.androidfinal.timer

import android.content.Context

/** 设置与计时状态持久化（SharedPreferences 即可满足课程项目）。 */
object PomodoroPrefs {
    private const val FILE = "pomodoro_prefs"

    private const val KEY_PHASE = "phase"
    private const val KEY_STATUS = "status"
    private const val KEY_REMAINING = "remainingMs"
    private const val KEY_TOTAL = "totalMs"
    private const val KEY_CYCLE = "completedFocusInCycle"
    private const val KEY_TASK = "taskId"
    private const val KEY_END_AT = "endAtElapsedMs"

    private const val KEY_FOCUS_MIN = "focusMinutes"
    private const val KEY_SHORT_MIN = "shortBreakMinutes"
    private const val KEY_LONG_MIN = "longBreakMinutes"
    private const val KEY_SOUND = "soundEnabled"
    private const val KEY_VIBRATE = "vibrateEnabled"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun loadSettings(context: Context): TimerSettings {
        val p = prefs(context)
        return TimerSettings(
            focusMinutes = p.getInt(KEY_FOCUS_MIN, 25),
            shortBreakMinutes = p.getInt(KEY_SHORT_MIN, 5),
            longBreakMinutes = p.getInt(KEY_LONG_MIN, 15),
            soundEnabled = p.getBoolean(KEY_SOUND, true),
            vibrateEnabled = p.getBoolean(KEY_VIBRATE, true)
        )
    }

    fun saveSettings(context: Context, settings: TimerSettings) {
        prefs(context).edit()
            .putInt(KEY_FOCUS_MIN, settings.focusMinutes)
            .putInt(KEY_SHORT_MIN, settings.shortBreakMinutes)
            .putInt(KEY_LONG_MIN, settings.longBreakMinutes)
            .putBoolean(KEY_SOUND, settings.soundEnabled)
            .putBoolean(KEY_VIBRATE, settings.vibrateEnabled)
            .apply()
    }

    fun loadSnapshot(context: Context): TimerSnapshot? {
        val p = prefs(context)
        if (!p.contains(KEY_PHASE)) return null
        return TimerSnapshot(
            phase = TimerPhase.valueOf(p.getString(KEY_PHASE, TimerPhase.FOCUS.name)!!),
            status = TimerStatus.valueOf(p.getString(KEY_STATUS, TimerStatus.IDLE.name)!!),
            remainingMs = p.getLong(KEY_REMAINING, 0L),
            totalMs = p.getLong(KEY_TOTAL, 0L),
            completedFocusInCycle = p.getInt(KEY_CYCLE, 0),
            taskId = if (p.contains(KEY_TASK)) p.getLong(KEY_TASK, 0L) else null,
            endAtElapsedMs = p.getLong(KEY_END_AT, 0L)
        )
    }

    fun saveSnapshot(context: Context, snapshot: TimerSnapshot) {
        prefs(context).edit()
            .putString(KEY_PHASE, snapshot.phase.name)
            .putString(KEY_STATUS, snapshot.status.name)
            .putLong(KEY_REMAINING, snapshot.remainingMs)
            .putLong(KEY_TOTAL, snapshot.totalMs)
            .putInt(KEY_CYCLE, snapshot.completedFocusInCycle)
            .putLong(KEY_TASK, snapshot.taskId ?: -1L)
            .putLong(KEY_END_AT, snapshot.endAtElapsedMs)
            .apply()
    }
}
