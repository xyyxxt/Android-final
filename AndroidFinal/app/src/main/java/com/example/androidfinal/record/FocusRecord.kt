package com.example.androidfinal.record

/** 一条完成的番茄专注记录。 */
data class FocusRecord(
    val id: Long = 0L,
    val durationMs: Long,
    val taskId: Long? = null,
    val finishedAt: Long = System.currentTimeMillis()
)
