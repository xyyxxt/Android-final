package com.example.androidfinal.record

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** 专注记录数据库，表为 focus_records。 */
class RecordDatabase private constructor(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    val recordDao: FocusRecordDao = SqliteFocusRecordDao(this)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_RECORDS_TABLE)
        db.execSQL(CREATE_FINISHED_AT_INDEX)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    }
    companion object {
        private const val DATABASE_NAME = "records.db"
        private const val DATABASE_VERSION = 1
        const val TABLE_RECORDS = "focus_records"
        const val COL_ID = "id"
        const val COL_DURATION_MS = "duration_ms"
        const val COL_TASK_ID = "task_id"
        const val COL_FINISHED_AT = "finished_at"

        private const val CREATE_RECORDS_TABLE = """
            CREATE TABLE $TABLE_RECORDS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_DURATION_MS INTEGER NOT NULL,
                $COL_TASK_ID INTEGER,
                $COL_FINISHED_AT INTEGER NOT NULL
            )
        """
        private const val CREATE_FINISHED_AT_INDEX =
            "CREATE INDEX idx_records_finished_at ON $TABLE_RECORDS ($COL_FINISHED_AT DESC)"
        @Volatile
        private var instance: RecordDatabase? = null
        fun getInstance(context: Context): RecordDatabase =
            instance ?: synchronized(this) {
                instance ?: RecordDatabase(context).also { instance = it }
            }
    }
}
