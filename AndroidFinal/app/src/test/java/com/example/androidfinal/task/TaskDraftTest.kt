package com.example.androidfinal.task

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskDraftTest {

    @Test
    fun `normalize trims fields and keeps valid estimate`() {
        val normalized = TaskDraft(
            title = "  写实验报告  ",
            note = "  先画图  ",
            estimatedPomodoros = 3
        ).normalizedOrNull()

        assertEquals("写实验报告", normalized?.title)
        assertEquals("先画图", normalized?.note)
        assertEquals(3, normalized?.estimatedPomodoros)
    }

    @Test
    fun `blank title is rejected`() {
        assertNull(TaskDraft(title = "   ").normalizedOrNull())
    }

    @Test
    fun `estimate outside one to ninety nine is rejected`() {
        assertNull(TaskDraft(title = "任务", estimatedPomodoros = 0).normalizedOrNull())
        assertNull(TaskDraft(title = "任务", estimatedPomodoros = 100).normalizedOrNull())
    }

    @Test
    fun `too long title and note are truncated`() {
        val normalized = TaskDraft(
            title = "a".repeat(TaskDraft.MAX_TITLE_LENGTH + 10),
            note = "b".repeat(TaskDraft.MAX_NOTE_LENGTH + 10)
        ).normalizedOrNull()

        assertEquals(TaskDraft.MAX_TITLE_LENGTH, normalized?.title?.length)
        assertEquals(TaskDraft.MAX_NOTE_LENGTH, normalized?.note?.length)
    }
}
