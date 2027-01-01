package com.example.androidfinal.record

import android.content.ContentValues
import android.database.Cursor

/** 专注记录表的 DAO。 */
interface FocusRecordDao {
    fun insert(record: FocusRecord): Long

    fun getAll(): List<FocusRecord>

    fun getSince(startInclusiveMs: Long): List<FocusRecord>

    fun deleteAll(): Int
}

/** 基于 SQLite 的专注记录 DAO 实现。 */
class SqliteFocusRecordDao(private val helper: RecordDatabase) : FocusRecordDao {

    override fun insert(record: FocusRecord): Long {
        val values = ContentValues().apply {
            put(RecordDatabase.COL_DURATION_MS, record.durationMs)
            if (record.taskId == null) {
                putNull(RecordDatabase.COL_TASK_ID)
            } else {
                put(RecordDatabase.COL_TASK_ID, record.taskId)
            }
            put(RecordDatabase.COL_FINISHED_AT, record.finishedAt)
        }
        return helper.writableDatabase.insertOrThrow(
            RecordDatabase.TABLE_RECORDS,
            null,
            values
        )
    }

    override fun getAll(): List<FocusRecord> =
        query(null, null)

    override fun getSince(startInclusiveMs: Long): List<FocusRecord> =
        query(
            "${RecordDatabase.COL_FINISHED_AT} >= ?",
            arrayOf(startInclusiveMs.toString())
        )

    override fun deleteAll(): Int =
        helper.writableDatabase.delete(RecordDatabase.TABLE_RECORDS, null, null)

    private fun query(selection: String?, selectionArgs: Array<String>?): List<FocusRecord> {
        val records = mutableListOf<FocusRecord>()
        helper.readableDatabase.query(
            RecordDatabase.TABLE_RECORDS,
            COLUMNS,
            selection,
            selectionArgs,
            null,
            null,
            ORDER_BY
        ).use { cursor ->
            while (cursor.moveToNext()) {
                records += cursor.toFocusRecord()
            }
        }
        return records
    }

    private fun Cursor.toFocusRecord(): FocusRecord = FocusRecord(
        id = getLong(getColumnIndexOrThrow(RecordDatabase.COL_ID)),
        durationMs = getLong(getColumnIndexOrThrow(RecordDatabase.COL_DURATION_MS)),
        taskId = getColumnIndexOrThrow(RecordDatabase.COL_TASK_ID).let { index ->
            if (isNull(index)) null else getLong(index)
        },
        finishedAt = getLong(getColumnIndexOrThrow(RecordDatabase.COL_FINISHED_AT))
    )
    private companion object {
        val COLUMNS = arrayOf(
            RecordDatabase.COL_ID,
            RecordDatabase.COL_DURATION_MS,
            RecordDatabase.COL_TASK_ID,
            RecordDatabase.COL_FINISHED_AT
        )
        const val ORDER_BY =
            "${RecordDatabase.COL_FINISHED_AT} DESC, ${RecordDatabase.COL_ID} DESC"
    }
}
