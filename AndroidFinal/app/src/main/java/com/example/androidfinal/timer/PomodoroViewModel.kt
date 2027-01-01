package com.example.androidfinal.timer

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 把 Service 的快照转成 Compose 可用的 StateFlow，并提供命令转发。
 */
class PomodoroViewModel : ViewModel() {

    private val _snapshot = MutableStateFlow(TimerSnapshot())
    val snapshot: StateFlow<TimerSnapshot> = _snapshot.asStateFlow()

    private val _failureDialog = MutableStateFlow(false)
    val failureDialog: StateFlow<Boolean> = _failureDialog.asStateFlow()

    private val _settings = MutableStateFlow(TimerSettings())
    val settings: StateFlow<TimerSettings> = _settings.asStateFlow()

    /** 每秒推进的时间，让 UI 重算剩余时间。 */
    var nowElapsedMs by mutableLongStateOf(SystemClock.elapsedRealtime())
        private set

    private val listener: (TimerSnapshot) -> Unit = { _snapshot.value = it }
    private val failureListener: () -> Unit = { _failureDialog.value = true }
    private val readyCallback: () -> Unit = { onServiceReady() }
    private var applicationContext: Context? = null
    private var attached = false

    fun attach(context: Context) {
        if (attached) return
        attached = true
        applicationContext = context.applicationContext
        PomodoroHolder.addSnapshotListener(listener)
        PomodoroHolder.addReadyCallback(readyCallback)
        FocusFailureBus.subscribe(failureListener)
        PomodoroHolder.bind(context)
        PomodoroHolder.service?.let {
            _snapshot.value = it.timer.snapshot()
            _settings.value = it.currentSettings()
        }
        if (PomodoroService.consumeFocusFailed(context)) {
            _failureDialog.value = true
        }
    }

    fun onServiceReady() {
        PomodoroHolder.service?.let {
            _snapshot.value = it.timer.snapshot()
            _settings.value = it.currentSettings()
        }
        val ctx = applicationContext ?: return
        if (PomodoroService.consumeFocusFailed(ctx)) {
            _failureDialog.value = true
        }
    }

    fun detach() {
        if (!attached) return
        attached = false
        PomodoroHolder.removeSnapshotListener(listener)
        PomodoroHolder.removeReadyCallback(readyCallback)
        FocusFailureBus.unsubscribe(failureListener)
        applicationContext = null
    }

    /** 从后台回到前台时再检查一次失败标记（防止 Service 判失败时 UI 不在前台）。 */
    fun checkFailureNow() {
        val ctx = applicationContext ?: return
        if (PomodoroService.peekFocusFailed(ctx)) {
            _failureDialog.value = true
        }
    }

    fun tickNow() {
        nowElapsedMs = SystemClock.elapsedRealtime()
    }

    fun start() = withService { it.start() }

    fun pause() = withService { it.pause() }

    fun reset() = withService { it.reset() }

    fun selectTask(taskId: Long?) = withService { it.selectTask(taskId) }

    fun updateSettings(settings: TimerSettings) {
        _settings.value = settings
        applicationContext?.let { PomodoroPrefs.saveSettings(it, settings) }
        PomodoroHolder.service?.let {
            it.updateSettings(settings)
            _snapshot.value = it.snapshotNow()
        }
    }

    fun dismissFailureDialog() {
        _failureDialog.value = false
    }

    private inline fun withService(block: (PomodoroTimer) -> Unit) {
        val timer = PomodoroHolder.timer ?: return
        block(timer)
        _snapshot.value = timer.snapshot()
    }

    override fun onCleared() {
        detach()
        super.onCleared()
    }
}

