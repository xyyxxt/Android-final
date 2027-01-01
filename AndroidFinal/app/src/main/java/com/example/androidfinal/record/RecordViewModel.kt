package com.example.androidfinal.record

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.androidfinal.timer.PomodoroHolder
import com.example.androidfinal.timer.TimerEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 监听番茄完成事件写入专注记录，并提供统计数据。 */
class RecordViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = RecordDatabase.getInstance(application).recordDao
    private val _summary = MutableStateFlow(StatsSummary())
    val summary: StateFlow<StatsSummary> = _summary.asStateFlow()
    private val _records = MutableStateFlow<List<FocusRecord>>(emptyList())
    val records: StateFlow<List<FocusRecord>> = _records.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private val dbMutex = Mutex()
    private val timerListener: (TimerEvent) -> Unit = { event ->
        if (event is TimerEvent.FocusCompleted) {
            insertRecord(event)
        }
    }
    init {
        refresh()
        PomodoroHolder.addEventListener(timerListener)
    }

    fun refresh() {
        viewModelScope.launch {
            val latest = withContext(Dispatchers.IO) {
                dbMutex.withLock { dao.getAll() }
            }
            publish(latest)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            val latest = withContext(Dispatchers.IO) {
                dbMutex.withLock {
                    dao.deleteAll()
                    dao.getAll()
                }
            }
            publish(latest)
        }
    }

    private fun insertRecord(event: TimerEvent.FocusCompleted) {
        val record = FocusRecord(
            durationMs = event.durationMs,
            taskId = event.taskId,
            finishedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            val latest = withContext(Dispatchers.IO) {
                dbMutex.withLock {
                    dao.insert(record)
                    dao.getAll()
                }
            }
            publish(latest)
        }
    }

    private fun publish(records: List<FocusRecord>) {
        _records.value = records
        _summary.value = StatsCalculator.summarize(records, System.currentTimeMillis())
        _loaded.value = true
    }

    override fun onCleared() {
        PomodoroHolder.removeEventListener(timerListener)
        super.onCleared()
    }
}
