package com.example.androidfinal.timer

/**
 * 纯逻辑番茄钟状态机，不依赖 Android，方便单元测试。
 *
 * 规则（与项目 PPT 一致）：
 *  - 默认 25 + 5，每完成 4 颗专注进入 15 分钟长休，再循环；
 *  - 专注结束自动进入休息并开始，休息结束自动开始下一颗专注；
 *  - 重置 = 放弃当前专注，轮次清零，回到 25:00 待开始；
 *  - 专注中切出 App = 本次失败，轮次清零，回到 25:00 待开始，不参与统计；
 *  - 只有 RUNNING 阶段结束才算完成，暂停 / 重置 / 失败都不写记录。
 *
 * “当前时间”一律由调用方传入（Screen 里用 SystemClock.elapsedRealtime()，
 * 测试里用自定义时间），这样恢复和测试都可控。
 */
class PomodoroEngine(
    settings: TimerSettings = TimerSettings()
) {
    private var settings: TimerSettings = settings

    var phase: TimerPhase = TimerPhase.FOCUS
        private set
    var status: TimerStatus = TimerStatus.IDLE
        private set
    /** 本轮已完成的专注颗数，0..3。 */
    var completedFocusInCycle: Int = 0
        private set
    var taskId: Long? = null
        private set

    /** RUNNING 时的结束时间（elapsedRealtime 毫秒）。 */
    var endAtElapsedMs: Long = 0L
        private set
    /** 当前阶段总时长。 */
    var totalMs: Long = settings.durationOf(TimerPhase.FOCUS)
        private set
    /** PAUSED / IDLE 时保存的剩余毫秒。 */
    var remainingMs: Long = totalMs
        private set

    fun snapshot(): TimerSnapshot = TimerSnapshot(
        phase = phase,
        status = status,
        remainingMs = remainingMs,
        totalMs = totalMs,
        completedFocusInCycle = completedFocusInCycle,
        taskId = taskId,
        endAtElapsedMs = endAtElapsedMs
    )

    fun snapshotAt(nowElapsedMs: Long): TimerSnapshot {
        val remaining = when (status) {
            TimerStatus.RUNNING -> (endAtElapsedMs - nowElapsedMs).coerceIn(0L, totalMs)
            else -> remainingMs
        }
        return snapshot().copy(remainingMs = remaining)
    }

    /** 空闲时更新需要立即生效，运行中只改设置，下一次切换阶段才生效。 */
    fun updateSettings(newSettings: TimerSettings) {
        settings = newSettings.copy(
            focusMinutes = TimerSettings.clampMinutes(newSettings.focusMinutes),
            shortBreakMinutes = TimerSettings.clampMinutes(newSettings.shortBreakMinutes),
            longBreakMinutes = TimerSettings.clampMinutes(newSettings.longBreakMinutes)
        )
        if (status == TimerStatus.IDLE) {
            totalMs = settings.durationOf(phase)
            remainingMs = totalMs
        }
    }

    /** 开始 / 继续。 */
    fun start(nowElapsedMs: Long) {
        if (status == TimerStatus.RUNNING) return
        if (remainingMs <= 0L) remainingMs = totalMs
        status = TimerStatus.RUNNING
        endAtElapsedMs = nowElapsedMs + remainingMs
    }

    /** 暂停，保存剩余时间，暂停期间不流失时间。 */
    fun pause(nowElapsedMs: Long) {
        if (status != TimerStatus.RUNNING) return
        remainingMs = (endAtElapsedMs - nowElapsedMs).coerceIn(0L, totalMs)
        status = TimerStatus.PAUSED
        endAtElapsedMs = 0L
    }

    /** 重置 = 放弃当前专注，轮次清零，回到专注待开始。 */
    fun reset(nowElapsedMs: Long): List<TimerEvent> {
        val wasRunning = status == TimerStatus.RUNNING
        phase = TimerPhase.FOCUS
        status = TimerStatus.IDLE
        completedFocusInCycle = 0
        totalMs = settings.durationOf(TimerPhase.FOCUS)
        remainingMs = totalMs
        endAtElapsedMs = 0L
        return if (wasRunning) listOf(TimerEvent.Abandoned(TimerPhase.FOCUS, "用户重置")) else emptyList()
    }

    /** 专注中切出 App：本次失败，轮次清零，回到专注待开始。 */
    fun abandonBecauseLeftApp(): List<TimerEvent> {
        if (phase != TimerPhase.FOCUS || status != TimerStatus.RUNNING) return emptyList()
        phase = TimerPhase.FOCUS
        status = TimerStatus.IDLE
        completedFocusInCycle = 0
        totalMs = settings.durationOf(TimerPhase.FOCUS)
        remainingMs = totalMs
        endAtElapsedMs = 0L
        return listOf(TimerEvent.Abandoned(TimerPhase.FOCUS, "专注中离开 App"))
    }

    /**
     * 推进到当前时间。RUNNING 且到点就产生事件并自动进入下一阶段；
     * 一次调用最多处理一个阶段（正常每秒调用一次足够）。
     */
    fun tick(nowElapsedMs: Long): List<TimerEvent> {
        if (status != TimerStatus.RUNNING || nowElapsedMs < endAtElapsedMs) return emptyList()

        val finishedPhase = phase
        val finishedDuration = totalMs
        val finishedTask = taskId
        val events = mutableListOf<TimerEvent>()

        when (finishedPhase) {
            TimerPhase.FOCUS -> {
                events += TimerEvent.FocusCompleted(finishedDuration, finishedTask, nowElapsedMs)
                completedFocusInCycle += 1
                val nextPhase = if (completedFocusInCycle >= FOCUS_PER_CYCLE) {
                    TimerPhase.LONG_BREAK
                } else {
                    TimerPhase.SHORT_BREAK
                }
                enterPhase(nextPhase, nowElapsedMs)
            }
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> {
                events += TimerEvent.BreakCompleted(finishedPhase, finishedDuration, finishedTask)
                if (finishedPhase == TimerPhase.LONG_BREAK) completedFocusInCycle = 0
                enterPhase(TimerPhase.FOCUS, nowElapsedMs)
            }
        }
        return events
    }

    private fun enterPhase(nextPhase: TimerPhase, nowElapsedMs: Long) {
        phase = nextPhase
        totalMs = settings.durationOf(nextPhase)
        remainingMs = totalMs
        status = TimerStatus.RUNNING
        endAtElapsedMs = nowElapsedMs + totalMs
        // 进入新阶段后，如果之前的任务还在就继续关联；任务模块可以再调用 selectTask 更换。
    }

    fun selectTask(newTaskId: Long?) {
        taskId = newTaskId
    }

    /** 从持久化状态恢复。 */
    fun restore(saved: TimerSnapshot) {
        phase = saved.phase
        status = saved.status
        completedFocusInCycle = saved.completedFocusInCycle.coerceIn(0, FOCUS_PER_CYCLE - 1)
        taskId = saved.taskId
        totalMs = saved.totalMs
        remainingMs = saved.remainingMs.coerceIn(0L, saved.totalMs)
        endAtElapsedMs = saved.endAtElapsedMs
    }

    companion object {
        const val FOCUS_PER_CYCLE = 4
    }
}
