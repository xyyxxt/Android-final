package com.example.androidfinal.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroEngineTest {

    private fun engine(settings: TimerSettings = TimerSettings()) = PomodoroEngine(settings)

    @Test
    fun `starts in focus idle with 25 minutes`() {
        val e = engine()
        val s = e.snapshot()
        assertEquals(TimerPhase.FOCUS, s.phase)
        assertEquals(TimerStatus.IDLE, s.status)
        assertEquals(25 * 60 * 1000L, s.remainingMs)
        assertEquals(25 * 60 * 1000L, s.totalMs)
        assertEquals(0, s.completedFocusInCycle)
    }

    @Test
    fun `start pause resume keeps remaining time`() {
        val e = engine()
        e.start(nowElapsedMs = 1_000L)
        e.pause(nowElapsedMs = 11_000L) // 过了 10 秒
        assertEquals(TimerStatus.PAUSED, e.status)
        assertEquals(25 * 60 * 1000L - 10_000L, e.remainingMs)
        // 暂停 5 年后时间不流失
        e.start(nowElapsedMs = 11_000L + 5L * 365 * 24 * 3600 * 1000)
        assertEquals(TimerStatus.RUNNING, e.status)
        assertEquals(25 * 60 * 1000L - 10_000L, e.snapshotAt(11_000L + 5L * 365 * 24 * 3600 * 1000).remainingMs)
    }

    @Test
    fun `focus end emits FocusCompleted and auto enters short break`() {
        val e = engine()
        e.start(nowElapsedMs = 0L)
        val finishAt = 25 * 60 * 1000L
        val events = e.tick(finishAt)
        assertEquals(1, events.size)
        assertTrue(events[0] is TimerEvent.FocusCompleted)
        val completed = events[0] as TimerEvent.FocusCompleted
        assertEquals(25 * 60 * 1000L, completed.durationMs)
        assertEquals(TimerPhase.SHORT_BREAK, e.phase)
        assertEquals(TimerStatus.RUNNING, e.status)
        assertEquals(1, e.completedFocusInCycle)
        assertEquals(5 * 60 * 1000L, e.totalMs)
    }

    @Test
    fun `fourth focus enters 15 minute long break then resets cycle`() {
        val e = engine()
        var now = 0L
        e.start(now)
        val phases = mutableListOf<TimerPhase>()
        repeat(4) { index ->
            // 专注到点
            now += 25 * 60 * 1000L
            e.tick(now)
            phases += e.phase
            // 休息结束
            now += if (e.phase == TimerPhase.LONG_BREAK) 15 * 60 * 1000L else 5 * 60 * 1000L
            e.tick(now)
            assertEquals(TimerPhase.FOCUS, e.phase)
        }
        assertEquals(
            listOf(
                TimerPhase.SHORT_BREAK,
                TimerPhase.SHORT_BREAK,
                TimerPhase.SHORT_BREAK,
                TimerPhase.LONG_BREAK
            ),
            phases
        )
        assertEquals(0, e.completedFocusInCycle)
    }

    @Test
    fun `reset abandons current focus and clears cycle`() {
        val e = engine()
        e.start(0L)
        e.tick(25 * 60 * 1000L) // 完成第一颗，进入短休
        val events = e.reset(26 * 60 * 1000L)
        assertEquals(1, events.size)
        assertTrue(events[0] is TimerEvent.Abandoned)
        assertEquals(TimerPhase.FOCUS, e.phase)
        assertEquals(TimerStatus.IDLE, e.status)
        assertEquals(0, e.completedFocusInCycle)
        assertEquals(25 * 60 * 1000L, e.remainingMs)
    }

    @Test
    fun `leaving app during focus fails the session and clears cycle`() {
        val e = engine()
        e.start(0L)
        e.tick(25 * 60 * 1000L)     // 完成一颗
        e.tick(30 * 60 * 1000L)     // 短休结束，自动开始专注
        val events = e.abandonBecauseLeftApp()
        assertEquals(1, events.size)
        assertTrue(events[0] is TimerEvent.Abandoned)
        assertEquals(TimerPhase.FOCUS, e.phase)
        assertEquals(TimerStatus.IDLE, e.status)
        assertEquals(0, e.completedFocusInCycle)
        assertEquals(25 * 60 * 1000L, e.remainingMs)
    }

    @Test
    fun `leaving during break is ignored`() {
        val e = engine()
        e.start(0L)
        e.tick(25 * 60 * 1000L)
        assertEquals(TimerPhase.SHORT_BREAK, e.phase)
        assertTrue(e.abandonBecauseLeftApp().isEmpty())
        assertEquals(TimerStatus.RUNNING, e.status)
        assertEquals(TimerPhase.SHORT_BREAK, e.phase)
    }

    @Test
    fun `settings change takes effect on next phase`() {
        val e = engine()
        e.start(0L)
        e.updateSettings(TimerSettings(focusMinutes = 1, shortBreakMinutes = 1, longBreakMinutes = 2))
        // 当前阶段仍是 25 分钟
        assertEquals(25 * 60 * 1000L, e.totalMs)
        e.tick(25 * 60 * 1000L)
        assertEquals(TimerPhase.SHORT_BREAK, e.phase)
        assertEquals(1 * 60 * 1000L, e.totalMs)
    }

    @Test
    fun `settings clamp to 1 through 120`() {
        val e = engine()
        e.updateSettings(TimerSettings(focusMinutes = 0, shortBreakMinutes = 999, longBreakMinutes = 60))
        assertEquals(1 * 60_000L, e.totalMs)
        assertEquals(120, TimerSettings.clampMinutes(999))
        e.reset(0L)
        assertEquals(1 * 60_000L, e.remainingMs)
    }

    @Test
    fun `task id travels with completed focus`() {
        val e = engine()
        e.selectTask(42L)
        e.start(0L)
        val events = e.tick(25 * 60 * 1000L)
        val completed = events.filterIsInstance<TimerEvent.FocusCompleted>().single()
        assertEquals(42L, completed.taskId)
    }

    @Test
    fun `paused focus never completes while paused`() {
        val e = engine()
        e.start(0L)
        e.pause(10_000L)
        assertTrue(e.tick(10_000_000L).isEmpty())
        assertEquals(TimerStatus.PAUSED, e.status)
    }

    @Test
    fun `snapshot restore keeps remaining time`() {
        val saved = TimerSnapshot(
            phase = TimerPhase.FOCUS,
            status = TimerStatus.PAUSED,
            remainingMs = 123_000L,
            totalMs = 25 * 60 * 1000L,
            completedFocusInCycle = 2,
            taskId = 7L
        )
        val e = engine()
        e.restore(saved)
        assertEquals(saved, e.snapshot())
    }

    @Test
    fun `abandon while idle produces no events`() {
        val e = engine()
        assertFalse(e.abandonBecauseLeftApp().any { it is TimerEvent.Abandoned && e.status != TimerStatus.IDLE })
        assertTrue(e.abandonBecauseLeftApp().isEmpty())
    }
}

