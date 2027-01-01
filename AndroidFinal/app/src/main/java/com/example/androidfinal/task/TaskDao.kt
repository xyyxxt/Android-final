package com.example.androidfinal.task

import android.content.ContentValues
import android.database.Cursor

/**
 * 任务表的 DAO（Data Access Object）接口。
 *
 * 所有 SQL 细节都收在 [SqliteTaskDao] 里，ViewModel 只依赖这个接口。
 */
interface TaskDao {
    /** 未完成任务排在前面，同组内按创建时间倒序。 */
    fun getAll(): List<TaskItem>

    fun getById(id: Long): TaskItem?

    fun insert(task: TaskItem): Long

    /** 只修改用户可编辑的字段，保留完成状态与实际番茄数。 */
    fun updateDetails(
        id: Long,
        title: String,
        note: String,
        estimatedPomodoros: Int
    ): Int

    fun delete(id: Long): Int

    fun setCompleted(id: Long, completed: Boolean, completedAt: Long?): Int

    /** 一颗关联该任务的专注正常完成时调用；已完成任务不再累加。 */
    fun incrementCompletedPomodoros(id: Long): Int
}

/**
 * 基于 [SQLiteOpenHelper] 的 DAO 实现。
 *
 * 这里没有引入 Room，而是直接用系统 SQLite，避免额外依赖和注解处理器；
 * 表结构、字段名统一在 [TaskDatabase] 中维护。
 */
class SqliteTaskDao(private val helper: TaskDatabase) : TaskDao {

    override fun getAll(): List<TaskItem> {
        val tasks = mutableListOf<TaskItem>()
        helper.readableDatabase.query(
            TaskDatabase.TABLE_TASKS,
            COLUMNS,
            null,
            null,
            null,
            null,
            ORDER_BY
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tasks += cursor.toTaskItem()
            }
        }
        return tasks
    }

    override fun getById(id: Long): TaskItem? {
        helper.readableDatabase.query(
            TaskDatabase.TABLE_TASKS,
            COLUMNS,
            "${TaskDatabase.COL_ID} = ?",
            arrayOf(id.toString()),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toTaskItem() else null
        }
    }

    override fun insert(task: TaskItem): Long {
        val values = ContentValues().apply {
            put(TaskDatabase.COL_TITLE, task.title)
            put(TaskDatabase.COL_NOTE, task.note)
            put(TaskDatabase.COL_ESTIMATED_POMODOROS, task.estimatedPomodoros)
            put(TaskDatabase.COL_COMPLETED_POMODOROS, task.completedPomodoros)
            put(TaskDatabase.COL_IS_COMPLETED, if (task.isCompleted) 1 else 0)
            put(TaskDatabase.COL_CREATED_AT, task.createdAt)
            if (task.completedAt == null) {
                putNull(TaskDatabase.COL_COMPLETED_AT)
            } else {
                put(TaskDatabase.COL_COMPLETED_AT, task.completedAt)
            }
        }
        return helper.writableDatabase.insertOrThrow(TaskDatabase.TABLE_TASKS, null, values)
    }

    override fun updateDetails(
        id: Long,
        title: String,
        note: String,
        estimatedPomodoros: Int
    ): Int {
        val values = ContentValues().apply {
            put(TaskDatabase.COL_TITLE, title)
            put(TaskDatabase.COL_NOTE, note)
            put(TaskDatabase.COL_ESTIMATED_POMODOROS, estimatedPomodoros)
        }
        return helper.writableDatabase.update(
            TaskDatabase.TABLE_TASKS,
            values,
            "${TaskDatabase.COL_ID} = ?",
            arrayOf(id.toString())
        )
    }

    override fun delete(id: Long): Int =
        helper.writableDatabase.delete(
            TaskDatabase.TABLE_TASKS,
            "${TaskDatabase.COL_ID} = ?",
            arrayOf(id.toString())
        )

    override fun setCompleted(id: Long, completed: Boolean, completedAt: Long?): Int {
        val values = ContentValues().apply {
            put(TaskDatabase.COL_IS_COMPLETED, if (completed) 1 else 0)
            if (completed && completedAt != null) {
                put(TaskDatabase.COL_COMPLETED_AT, completedAt)
            } else {
                putNull(TaskDatabase.COL_COMPLETED_AT)
            }
        }
        return helper.writableDatabase.update(
            TaskDatabase.TABLE_TASKS,
            values,
            "${TaskDatabase.COL_ID} = ?",
            arrayOf(id.toString())
        )
    }

    override fun incrementCompletedPomodoros(id: Long): Int {
        // 用 SQL 自增，避免“先读后写”在并发操作下丢失次数。
        val sql = "UPDATE ${TaskDatabase.TABLE_TASKS} " +
            "SET ${TaskDatabase.COL_COMPLETED_POMODOROS} = " +
            "${TaskDatabase.COL_COMPLETED_POMODOROS} + 1 " +
            "WHERE ${TaskDatabase.COL_ID} = ? " +
            "AND ${TaskDatabase.COL_IS_COMPLETED} = 0 " +
            "AND ${TaskDatabase.COL_COMPLETED_POMODOROS} < ${MAX_COMPLETED_POMODOROS}"
        val statement = helper.writableDatabase.compileStatement(sql)
        return try {
            statement.bindLong(1, id)
            statement.executeUpdateDelete()
        } finally {
            statement.close()
        }
    }

    private fun Cursor.toTaskItem(): TaskItem = TaskItem(
        id = getLong(getColumnIndexOrThrow(TaskDatabase.COL_ID)),
        title = getString(getColumnIndexOrThrow(TaskDatabase.COL_TITLE)),
        note = getString(getColumnIndexOrThrow(TaskDatabase.COL_NOTE)),
        estimatedPomodoros = getInt(getColumnIndexOrThrow(TaskDatabase.COL_ESTIMATED_POMODOROS)),
        completedPomodoros = getInt(getColumnIndexOrThrow(TaskDatabase.COL_COMPLETED_POMODOROS)),
        isCompleted = getInt(getColumnIndexOrThrow(TaskDatabase.COL_IS_COMPLETED)) != 0,
        createdAt = getLong(getColumnIndexOrThrow(TaskDatabase.COL_CREATED_AT)),
        completedAt = getColumnIndexOrThrow(TaskDatabase.COL_COMPLETED_AT).let { index ->
            if (isNull(index)) null else getLong(index)
        }
    )

    private companion object {
        const val MAX_COMPLETED_POMODOROS = 99_999

        val COLUMNS = arrayOf(
            TaskDatabase.COL_ID,
            TaskDatabase.COL_TITLE,
            TaskDatabase.COL_NOTE,
            TaskDatabase.COL_ESTIMATED_POMODOROS,
            TaskDatabase.COL_COMPLETED_POMODOROS,
            TaskDatabase.COL_IS_COMPLETED,
            TaskDatabase.COL_CREATED_AT,
            TaskDatabase.COL_COMPLETED_AT
        )

        const val ORDER_BY =
            "${TaskDatabase.COL_IS_COMPLETED} ASC, " +
                "${TaskDatabase.COL_CREATED_AT} DESC, " +
                "${TaskDatabase.COL_ID} DESC"
    }
}
