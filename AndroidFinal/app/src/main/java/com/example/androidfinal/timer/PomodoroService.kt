package com.example.androidfinal.timer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.androidfinal.MainActivity
import com.example.androidfinal.R
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 成员 A 的核心服务：
 *  - 唯一的状态写入方（单一状态源），其它模块通过 [PomodoroTimer] 读写；
 *  - 前台服务 + 通知栏常驻倒计时（每秒刷新一次剩余时间）；
 *  - 倒计时结束：震动 + 提示音 + 通知提醒，并自动进入下一阶段；
 *  - 专注进行中切出 App：判失败，本次不写记录；
 *  - 进程被清除后下次启动：若上次在 RUNNING，同样判失败。
 *
 * 计时全程使用 elapsedRealtime（关机重启会重置，因此强停/关机后只保证回到初始状态）。
 */
class PomodoroService : Service() {

    private lateinit var engine: PomodoroEngine
    private lateinit var notificationManager: NotificationManager
    private var settings: TimerSettings = TimerSettings()
    private val handler = Handler(Looper.getMainLooper())
    private var startedForeground = false

    private val snapshotListeners = CopyOnWriteArrayList<(TimerSnapshot) -> Unit>()
    private val eventListeners = CopyOnWriteArrayList<(TimerEvent) -> Unit>()
    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        val service: PomodoroService get() = this@PomodoroService
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            tick()
            if (engine.status == TimerStatus.RUNNING) handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannels()
        settings = PomodoroPrefs.loadSettings(this)
        engine = PomodoroEngine(settings)

        val saved = PomodoroPrefs.loadSnapshot(this)
        if (saved != null) {
            engine.restore(saved)
            // 进程被系统回收 / 从最近任务划掉：不再弹确认，直接判失败。
            if (saved.status == TimerStatus.RUNNING) {
                engine.abandonBecauseLeftApp().forEach(::dispatchEvent)
                flagFocusFailed()
                PomodoroPrefs.saveSnapshot(this, engine.snapshot())
                FocusFailureBus.emit()
            }
        }
        notifySnapshot()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> timer.start()
            ACTION_PAUSE -> timer.pause()
            ACTION_RESET -> timer.reset()
            ACTION_APP_LEFT -> handleAppLeft()
            ACTION_STOP -> {
                handler.removeCallbacks(tickRunnable)
                stopSelf()
            }
            else -> if (engine.status == TimerStatus.RUNNING) ensureForeground()
        }
        return START_STICKY
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val events = engine.tick(now)
        if (events.isNotEmpty()) {
            events.forEach { event ->
                dispatchEvent(event)
                if (event is TimerEvent.FocusCompleted || event is TimerEvent.BreakCompleted) {
                    Reminder.fire(this, settings, event)
                    postCompletionNotification(event)
                }
            }
            persistAndPost()
        } else if (engine.status == TimerStatus.RUNNING) {
            updateNotification()
            notifySnapshot()
        }
    }

    /** 支持接口调用和通知栏按钮同时触发，所以是幂等的。 */
    private fun handleAppLeft() {
        if (engine.phase != TimerPhase.FOCUS || engine.status != TimerStatus.RUNNING) return
        engine.abandonBecauseLeftApp().forEach(::dispatchEvent)
        flagFocusFailed()
        persistAndPost()
        // UI 可能已经回到前台，主动通知一次失败标记让弹窗出现。
        FocusFailureBus.emit()
    }

    private fun flagFocusFailed() {
        getSharedPreferences(FILE_TIMER_EVENTS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FOCUS_FAILED_PENDING, true)
            .apply()
    }

    private fun ensureForeground() {
        if (startedForeground) return
        startForeground(
            FOREGROUND_NOTIFICATION_ID,
            buildCountdownNotification(engine.snapshotAt(SystemClock.elapsedRealtime())).build()
        )
        startedForeground = true
    }

    private fun persistAndPost() {
        PomodoroPrefs.saveSnapshot(this, engine.snapshot())
        if (engine.status == TimerStatus.RUNNING) {
            ensureForeground()
            updateNotification()
            handler.removeCallbacks(tickRunnable)
            handler.postDelayed(tickRunnable, TICK_MS)
        } else {
            handler.removeCallbacks(tickRunnable)
            if (startedForeground) {
                stopForegroundCompat()
                startedForeground = false
            }
        }
        notifySnapshot()
    }

    private fun updateNotification() {
        notificationManager.notify(
            FOREGROUND_NOTIFICATION_ID,
            buildCountdownNotification(engine.snapshotAt(SystemClock.elapsedRealtime())).build()
        )
    }

    private fun dispatchEvent(event: TimerEvent) {
        eventListeners.forEach { it(event) }
        // 成员 C：在 FocusCompleted 上写入专注记录（暂停 / 重置 / 失败不会产生该事件）。
    }

    private fun notifySnapshot() {
        val snapshot = engine.snapshot()
        snapshotListeners.forEach { it(snapshot) }
    }

    // ---------- 通知 ----------

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val countdown = NotificationChannel(
                CHANNEL_COUNTDOWN,
                "番茄倒计时",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "专注 / 休息进行中的常驻通知"
                setShowBadge(false)
            }
            val alert = NotificationChannel(
                CHANNEL_ALERT,
                "计时结束提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "专注或休息结束时的提醒通知" }
            notificationManager.createNotificationChannels(listOf(countdown, alert))
        }
    }

    private fun buildCountdownNotification(snapshot: TimerSnapshot): NotificationCompat.Builder {
        val remaining = formatDuration(snapshot.remainingMs)
        val text = if (snapshot.phase == TimerPhase.FOCUS && snapshot.status == TimerStatus.RUNNING) {
            "专注进行中，剩余 $remaining"
        } else {
            "${snapshot.phase.label} 剩余 $remaining"
        }
        val action = if (snapshot.status == TimerStatus.RUNNING) ACTION_PAUSE else ACTION_START
        val actionLabel = if (snapshot.status == TimerStatus.RUNNING) "暂停" else "开始"

        return NotificationCompat.Builder(this, CHANNEL_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(snapshot.phase.label)
            .setContentText(text)
            .setContentIntent(contentIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, actionLabel, servicePendingIntent(action))
    }

    private fun postCompletionNotification(event: TimerEvent) {
        val title: String
        val content: String
        when (event) {
            is TimerEvent.FocusCompleted -> {
                title = "专注完成"
                content = "已完成 ${formatDuration(event.durationMs)} 专注，休息一下"
            }
            is TimerEvent.BreakCompleted -> {
                title = "休息结束"
                content = "准备开始下一颗番茄"
            }
            is TimerEvent.Abandoned -> return
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(this).notify(COMPLETION_NOTIFICATION_ID, notification)
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun servicePendingIntent(action: String): PendingIntent {
        val intent = Intent(this, PomodoroService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // ---------- 对外接口（成员 C / D 通过 PomodoroTimer 调用） ----------

    val timer: PomodoroTimer = object : PomodoroTimer {
        override fun snapshot(): TimerSnapshot = engine.snapshot()

        override fun start() {
            engine.start(SystemClock.elapsedRealtime())
            persistAndPost()
        }

        override fun pause() {
            engine.pause(SystemClock.elapsedRealtime())
            persistAndPost()
        }

        override fun reset() {
            engine.reset(SystemClock.elapsedRealtime()).forEach(::dispatchEvent)
            persistAndPost()
        }

        override fun selectTask(taskId: Long?) {
            engine.selectTask(taskId)
            PomodoroPrefs.saveSnapshot(this@PomodoroService, engine.snapshot())
        }

        override fun abandonBecauseLeftApp() = handleAppLeft()
    }

    fun snapshotAt(nowElapsedMs: Long): TimerSnapshot = engine.snapshotAt(nowElapsedMs)

    /** 按 elapsedRealtime 取最新的剩余时间。 */
    fun snapshotNow(): TimerSnapshot = engine.snapshotAt(SystemClock.elapsedRealtime())

    fun addSnapshotListener(listener: (TimerSnapshot) -> Unit) {
        snapshotListeners += listener
    }

    fun removeSnapshotListener(listener: (TimerSnapshot) -> Unit) {
        snapshotListeners -= listener
    }

    fun addEventListener(listener: (TimerEvent) -> Unit) {
        eventListeners += listener
    }

    fun removeEventListener(listener: (TimerEvent) -> Unit) {
        eventListeners -= listener
    }

    fun updateSettings(newSettings: TimerSettings) {
        settings = newSettings.copy(
            focusMinutes = TimerSettings.clampMinutes(newSettings.focusMinutes),
            shortBreakMinutes = TimerSettings.clampMinutes(newSettings.shortBreakMinutes),
            longBreakMinutes = TimerSettings.clampMinutes(newSettings.longBreakMinutes)
        )
        engine.updateSettings(settings)
        PomodoroPrefs.saveSettings(this, settings)
        persistAndPost()
    }

    fun currentSettings(): TimerSettings = settings

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        snapshotListeners.clear()
        eventListeners.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    companion object {
        const val CHANNEL_COUNTDOWN = "channel_countdown"
        const val CHANNEL_ALERT = "channel_alert"
        const val FOREGROUND_NOTIFICATION_ID = 1001
        const val COMPLETION_NOTIFICATION_ID = 1002
        private const val TICK_MS = 1000L

        private const val FILE_TIMER_EVENTS = "timer_events"
        private const val KEY_FOCUS_FAILED_PENDING = "focus_failed_pending"

        const val ACTION_START = "com.example.androidfinal.timer.action.START"
        const val ACTION_PAUSE = "com.example.androidfinal.timer.action.PAUSE"
        const val ACTION_RESET = "com.example.androidfinal.timer.action.RESET"
        const val ACTION_STOP = "com.example.androidfinal.timer.action.STOP"
        const val ACTION_APP_LEFT = "com.example.androidfinal.timer.action.APP_LEFT"

        fun start(context: Context, action: String) {
            val intent = Intent(context, PomodoroService::class.java).setAction(action)
            context.startService(intent)
        }

        /** 进程被清除后，UI 首次读取失败标记。 */
        fun consumeFocusFailed(context: Context): Boolean {
            val prefs = context.getSharedPreferences(FILE_TIMER_EVENTS, Context.MODE_PRIVATE)
            val failed = prefs.getBoolean(KEY_FOCUS_FAILED_PENDING, false)
            if (failed) prefs.edit().putBoolean(KEY_FOCUS_FAILED_PENDING, false).apply()
            return failed
        }

        /** 不消费，只读（用于 UI 恢复时的兜底判断）。 */
        fun peekFocusFailed(context: Context): Boolean =
            context.getSharedPreferences(FILE_TIMER_EVENTS, Context.MODE_PRIVATE)
                .getBoolean(KEY_FOCUS_FAILED_PENDING, false)

        fun formatDuration(ms: Long): String {
            val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
            return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
        }
    }
}

