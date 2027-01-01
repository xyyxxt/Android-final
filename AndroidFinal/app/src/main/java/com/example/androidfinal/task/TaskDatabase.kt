package com.example.androidfinal.task

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 任务模块的数据库。
 *
 * 表任务：tasks
 *  - id                    主键，自增
 *  - title                 任务名称
 *  - note                  备注
 *  - estimated_pomodoros   预计番茄数（1..99）
 *  - completed_pomodoros   已完成的番茄数，由 FocusCompleted 事件累加
 *  - is_completed          是否手动标记完成，0/1
 *  - created_at            创建时间（毫秒时间戳）
 *  - completed_at          完成时间，未完成时为 NULL
 */
class TaskDatabase private constructor(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    /** 这个 DAO 与数据库同生命周期，可以在 ViewModel 里长期持有。 */
    val taskDao: TaskDao = SqliteTaskDao(this)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_TASKS_TABLE)
        db.execSQL(CREATE_TASK_INDEX)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 当前只有版本 1，后续新增字段时在这里做增量迁移。
    }

    companion object {
        private const val DATABASE_NAME = "tasks.db"
        private const val DATABASE_VERSION = 1

        const val TABLE_TASKS = "tasks"
        const val COL_ID = "id"
        const val COL_TITLE = "title"
        const val COL_NOTE = "note"
        const val COL_ESTIMATED_POMODOROS = "estimated_pomodoros"
        const val COL_COMPLETED_POMODOROS = "completed_pomodoros"
        const val COL_IS_COMPLETED = "is_completed"
        const val COL_CREATED_AT = "created_at"
        const val COL_COMPLETED_AT = "completed_at"

        private const val CREATE_TASKS_TABLE = """
            CREATE TABLE $TABLE_TASKS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL,
                $COL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_ESTIMATED_POMODOROS INTEGER NOT NULL DEFAULT 1,
                $COL_COMPLETED_POMODOROS INTEGER NOT NULL DEFAULT 0,
                $COL_IS_COMPLETED INTEGER NOT NULL DEFAULT 0,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_COMPLETED_AT INTEGER
            )
        """

        private const val CREATE_TASK_INDEX =
            "CREATE INDEX idx_tasks_completed_created ON $TABLE_TASKS " +
                "($COL_IS_COMPLETED, $COL_CREATED_AT DESC)"

        @Volatile
        private var instance: TaskDatabase? = null

        fun getInstance(context: Context): TaskDatabase =
            instance ?: synchronized(this) {
                instance ?: TaskDatabase(context).also { instance = it }
            }
    }
}
