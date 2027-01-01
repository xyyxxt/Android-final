package com.example.androidfinal.task

/**
 * 任务清单中的一条任务，对应数据库表 tasks。
 *
 * @param estimatedPomodoros 预计需要几颗番茄完成
 * @param completedPomodoros 实际已经完成的番茄数（由番茄钟完成事件累加）
 * @param isCompleted 是否已手动标记完成
 */
data class TaskItem(
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val estimatedPomodoros: Int = 1,
    val completedPomodoros: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

/**
 * 新增 / 编辑任务时由编辑框提交的数据。
 */
data class TaskDraft(
    val title: String,
    val note: String = "",
    val estimatedPomodoros: Int = 1
) {
    /**
     * 做一次统一清洗；标题为空或预计番茄数越界时返回 null。
     * 具体界面会先校验并给出错误提示，这里再兜底一次。
     */
    fun normalizedOrNull(): TaskDraft? {
        val cleanTitle = title.trim().take(MAX_TITLE_LENGTH)
        if (cleanTitle.isEmpty()) return null
        if (estimatedPomodoros !in 1..MAX_ESTIMATED_POMODOROS) return null
        return TaskDraft(
            title = cleanTitle,
            note = note.trim().take(MAX_NOTE_LENGTH),
            estimatedPomodoros = estimatedPomodoros
        )
    }

    companion object {
        const val MAX_TITLE_LENGTH = 80
        const val MAX_NOTE_LENGTH = 500
        const val MAX_ESTIMATED_POMODOROS = 99
    }
}
