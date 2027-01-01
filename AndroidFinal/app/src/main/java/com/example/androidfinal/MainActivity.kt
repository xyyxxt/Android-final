package com.example.androidfinal

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.androidfinal.timer.PomodoroHolder
import com.example.androidfinal.ui.AppShell
import com.example.androidfinal.ui.theme.AndroidFinalTheme

class MainActivity : ComponentActivity() {

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 拒绝也不影响计时，只是看不到通知栏和结束通知 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            AndroidFinalTheme {
                TimerEntry()
            }
        }
    }
}

/**
 * 负责“专注中离开 App 判失败”的监听，并承载底部导航容器 [AppShell]。
 *
 * 口径（与成员 A 确认）：
 *  - 按 Home / 打开别的 App / 从最近任务划掉，算离开；回来判失败；
 *  - 锁屏后解锁（仍是同一个 App 页面）不算离开，继续专注；
 *  - 只有专注阶段生效，短休 / 长休不受影响。
 */
@Composable
private fun TimerEntry() {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                // 锁屏也会走 ON_PAUSE/ON_STOP，所以这里要排除锁屏；
                // 下拉通知栏、权限弹窗只走 ON_PAUSE，不会走 ON_STOP，因此不会误判。
                Lifecycle.Event.ON_STOP -> {
                    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    if (keyguard?.isKeyguardLocked != true) {
                        PomodoroHolder.service?.timer?.abandonBecauseLeftApp()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    // 回到前台时顺带刷新一次失败弹窗标记。
                    com.example.androidfinal.timer.FocusFailureBus.emitIfPending(context)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AppShell()
}
