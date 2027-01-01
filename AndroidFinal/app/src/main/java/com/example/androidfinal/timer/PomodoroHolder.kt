package com.example.androidfinal.timer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import java.util.concurrent.CopyOnWriteArrayList

/**
 * UI 与 PomodoroService 之间的桥。
 *
 * 成员 D 的页面只需要拿 [PomodoroHolder.timer] 这个 [PomodoroTimer] 接口；
 * 成员 C 的统计模块通过 [PomodoroHolder.addEventListener] 监听 FocusCompleted。
 */
object PomodoroHolder {
    @Volatile
    var service: PomodoroService? = null
        private set

    private var bound = false

    /** 连接建立前就开始监听的回调，连上后补挂。 */
    private val pendingSnapshotListeners = CopyOnWriteArrayList<(TimerSnapshot) -> Unit>()
    private val pendingEventListeners = CopyOnWriteArrayList<(TimerEvent) -> Unit>()
    private val readyCallbacks = CopyOnWriteArrayList<() -> Unit>()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val local = binder as? PomodoroService.LocalBinder ?: return
            val s = local.service
            service = s
            pendingSnapshotListeners.forEach(s::addSnapshotListener)
            pendingEventListeners.forEach(s::addEventListener)
            readyCallbacks.forEach { it() }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    fun bind(context: Context) {
        if (bound) return
        val intent = Intent(context, PomodoroService::class.java)
        context.applicationContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        bound = true
    }

    fun unbind(context: Context) {
        if (!bound) return
        context.applicationContext.unbindService(connection)
        bound = false
        service = null
    }

    /** 成员 D 通过它控制计时。 */
    val timer: PomodoroTimer?
        get() = service?.timer

    fun addSnapshotListener(listener: (TimerSnapshot) -> Unit) {
        pendingSnapshotListeners += listener
        service?.addSnapshotListener(listener)
    }

    fun removeSnapshotListener(listener: (TimerSnapshot) -> Unit) {
        pendingSnapshotListeners -= listener
        service?.removeSnapshotListener(listener)
    }

    /** Service 连通后回调（用于第一次读取快照 / 失败标记）。 */
    fun addReadyCallback(callback: () -> Unit) {
        readyCallbacks += callback
        if (service != null) callback()
    }

    fun removeReadyCallback(callback: () -> Unit) {
        readyCallbacks -= callback
    }

    fun addEventListener(listener: (TimerEvent) -> Unit) {
        pendingEventListeners += listener
        service?.addEventListener(listener)
    }

    fun removeEventListener(listener: (TimerEvent) -> Unit) {
        pendingEventListeners -= listener
        service?.removeEventListener(listener)
    }
}

/** Service 判失败时通知 UI 弹出失败弹窗（UI 可能已经在后台/没有重新 bind）。 */
object FocusFailureBus {
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun subscribe(listener: () -> Unit) {
        listeners += listener
    }

    fun unsubscribe(listener: () -> Unit) {
        listeners -= listener
    }

    fun emit() {
        listeners.forEach { it() }
    }

    /** 回到前台时检查是否存在未消费的失败标记，有则弹窗。 */
    fun emitIfPending(context: android.content.Context) {
        if (PomodoroService.peekFocusFailed(context)) {
            PomodoroService.consumeFocusFailed(context)
            emit()
        }
    }
}
