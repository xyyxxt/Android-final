package com.example.androidfinal.timer

/** 番茄钟阶段。 */
enum class TimerPhase(val label: String) {
    FOCUS("专注"),
    SHORT_BREAK("短休"),
    LONG_BREAK("长休")
}

enum class TimerStatus {
    /** 当前阶段未开始，等待用户点“开始”。 */
    IDLE,

    /** 正在计时。 */
    RUNNING,

    /** 已暂停，剩余时间保持不变。 */
    PAUSED
}

/**
 * 成员 A 对外暴露的唯一状态快照。
 *
 * [remainingMs] 在 RUNNING 时由调用方按“endAt - 当前时间”实时计算，
 * 不需要依赖 Service 每秒推送。
 */
data class TimerSnapshot(
    val phase: TimerPhase = TimerPhase.FOCUS,
    val status: TimerStatus = TimerStatus.IDLE,
    /** 当前阶段剩余毫秒（PAUSED / IDLE 时为固定值；RUNNING 时调用 [remainingAt] 获取实时值）。 */
    val remainingMs: Long = 25 * 60 * 1000L,
    /** 当前阶段总时长，用于圆环比例。 */
    val totalMs: Long = 25 * 60 * 1000L,
    /** 本轮已经完成的专注颗数，0..3；第 4 颗完成后进入长休。 */
    val completedFocusInCycle: Int = 0,
    /** 关联任务，由任务模块（成员 D）传入；A 不负责展示。 */
    val taskId: Long? = null,
    /** RUNNING 时的结束时间戳，基于 SystemClock.elapsedRealtime()。 */
    val endAtElapsedMs: Long = 0L
) {
    /** 某一时刻的剩余毫秒数。 */
    fun remainingAt(nowElapsedMs: Long): Long = when (status) {
        TimerStatus.RUNNING -> (endAtElapsedMs - nowElapsedMs).coerceIn(0L, totalMs)
        else -> remainingMs
    }
}

/**
 * 计时过程中产生的事件，供记录统计（成员 C）和 UI 监听。
 *
 * 统计口径：只有 [FocusCompleted] 会被成员 C 写入记录；
 * 暂停、重置、切换 App 都**不会**产生完成事件。
 */
sealed interface TimerEvent {
    /** 一颗专注正常计时结束。 */
    data class FocusCompleted(
        val durationMs: Long,
        val taskId: Long?,
        val finishedAtElapsedMs: Long
    ) : TimerEvent

    /** 短休 / 长休结束。 */
    data class BreakCompleted(
        val phase: TimerPhase,
        val durationMs: Long,
        val taskId: Long?
    ) : TimerEvent

    /** 用户主动放弃（点重置，或专注中切出 App）。本次不入记录。 */
    data class Abandoned(val phase: TimerPhase, val reason: String) : TimerEvent
}

/** 对外接口：成员 C（记录统计）和成员 D（UI / 任务联动）只依赖这个接口。 */
interface PomodoroTimer {
    /** 当前状态快照，线程安全，由 Service 写入。 */
    fun snapshot(): TimerSnapshot

    /** 开始 / 恢复当前阶段。 */
    fun start()

    /** 暂停当前阶段，保留剩余时间。 */
    fun pause()

    /** 放弃当前专注，轮次清零，回到“专注”待开始。 */
    fun reset()

    /** 关联任务（成员 D 调）。 */
    fun selectTask(taskId: Long?)

    /** 专注中切出 App / 进程被清除时调用：本次专注判失败，不写记录。 */
    fun abandonBecauseLeftApp()
}
