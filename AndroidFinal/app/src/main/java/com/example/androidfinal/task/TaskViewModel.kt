package com.example.androidfinal.task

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

/**
 * 任务清单的状态与业务操作。
 *
 * 数据库读写全部放到 IO 线程，并用 [dbMutex] 串行化，避免快速增删改时
 * 出现过期列表覆盖新列表的情况。
 *
 * 同时监听番茄钟的 FocusCompleted 事件：如果当前专注关联了任务，
 * 就在数据库中把该任务的“已完成番茄数”加一。
 */
class TaskViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = TaskDatabase.getInstance(application).taskDao

    private val _tasks = MutableStateFlow<List<TaskItem>>(emptyList())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val dbMutex = Mutex()

    private val timerListener: (TimerEvent) -> Unit = { event ->
        if (event is TimerEvent.FocusCompleted) {
            event.taskId?.let(::incrementCompletedPomodoros)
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
            _tasks.value = latest
            _loaded.value = true
        }
    }

    fun addTask(draft: TaskDraft) {
        val clean = draft.normalizedOrNull() ?: return
        mutate { taskDao ->
            taskDao.insert(
                TaskItem(
                    title = clean.title,
                    note = clean.note,
                    estimatedPomodoros = clean.estimatedPomodoros
                )
            )
        }
    }

    fun updateTask(id: Long, draft: TaskDraft) {
        val clean = draft.normalizedOrNull() ?: return
        mutate { taskDao ->
            taskDao.updateDetails(
                id = id,
                title = clean.title,
                note = clean.note,
                estimatedPomodoros = clean.estimatedPomodoros
            )
        }
    }

    fun setCompleted(id: Long, completed: Boolean) {
        mutate { taskDao ->
            val task = taskDao.getById(id) ?: return@mutate
            val completedAt = when {
                !completed -> null
                task.isCompleted -> task.completedAt ?: System.currentTimeMillis()
                else -> System.currentTimeMillis()
            }
            taskDao.setCompleted(id, completed, completedAt)
        }
    }

    fun deleteTask(id: Long) {
        mutate { taskDao -> taskDao.delete(id) }
    }

    private fun incrementCompletedPomodoros(taskId: Long) {
        viewModelScope.launch {
            val latest = withContext(Dispatchers.IO) {
                dbMutex.withLock {
                    dao.incrementCompletedPomodoros(taskId)
                    dao.getAll()
                }
            }
            _tasks.value = latest
            _loaded.value = true
        }
    }

    /** 执行一次写操作，然后把最新列表整体更新给 UI。 */
    private fun mutate(block: (TaskDao) -> Unit) {
        viewModelScope.launch {
            val latest = withContext(Dispatchers.IO) {
                dbMutex.withLock {
                    block(dao)
                    dao.getAll()
                }
            }
            _tasks.value = latest
            _loaded.value = true
        }
    }

    override fun onCleared() {
        PomodoroHolder.removeEventListener(timerListener)
        super.onCleared()
    }
}
