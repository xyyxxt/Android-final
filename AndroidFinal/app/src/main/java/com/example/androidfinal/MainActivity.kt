package com.example.androidfinal

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.androidfinal.timer.PomodoroHolder
import com.example.androidfinal.timer.PomodoroViewModel
import com.example.androidfinal.timer.TimerPhase
import com.example.androidfinal.timer.TimerStatus
import com.example.androidfinal.ui.AppShell
import com.example.androidfinal.ui.theme.AndroidFinalTheme

class MainActivity : ComponentActivity() {

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 拒绝也不影响计时，只是看不到通知栏和结束通知 */ }

    /** 专注中按返回键时是否显示“专注中”提示框。 */
    private var showFocusExitDialog by mutableStateOf(false)

    /** 专注进行中才启用，用于拦截系统返回键。 */
    private lateinit var focusBackCallback: OnBackPressedCallback

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // OnBackPressedDispatcher：专注运行中拦截返回键，弹出“专注中”确认框；
        // 非专注状态保持系统默认返回行为。
        focusBackCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                showFocusExitDialog = true
            }
        }
        onBackPressedDispatcher.addCallback(this, focusBackCallback)

        setContent {
            AndroidFinalTheme {
                val pomodoroViewModel: PomodoroViewModel = viewModel()
                val snapshot by pomodoroViewModel.snapshot.collectAsState()
                val focusRunning = snapshot.phase == TimerPhase.FOCUS &&
                    snapshot.status == TimerStatus.RUNNING

                // 计时状态必须由 Activity 级别统一绑定，保证不在“专注”页时
                // 也能及时拿到最新快照（严格模式的返回键拦截依赖它）。
                DisposableEffect(pomodoroViewModel) {
                    pomodoroViewModel.attach(this@MainActivity)
                    onDispose { pomodoroViewModel.detach() }
                }

                LaunchedEffect(focusRunning) {
                    focusBackCallback.isEnabled = focusRunning
                    if (!focusRunning) showFocusExitDialog = false
                }

                TimerEntry(pomodoroViewModel = pomodoroViewModel)

                if (showFocusExitDialog) {
                    AlertDialog(
                        onDismissRequest = { showFocusExitDialog = false },
                        title = { Text("专注中") },
                        text = {
                            Text(
                                "当前专注尚未结束，返回键已锁定。\n" +
                                    "放弃会清零本轮进度，且不会写入专注记录。"
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showFocusExitDialog = false
                                    pomodoroViewModel.reset()
                                    finish()
                                }
                            ) {
                                Text("放弃并退出")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showFocusExitDialog = false }) {
                                Text("继续专注")
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * 负责“专注中离开 App 判失败”的生命周期监听，并承载底部导航容器 [AppShell]。
 *
 * 口径（与成员 A 确认）：
 *  - 按 Home / 打开别的 App / 从最近任务划掉，算离开；回来判失败；
 *  - 锁屏后解锁（仍是同一个 App 页面）不算离开，继续专注；
 *  - 只有专注阶段生效，短休 / 长休不受影响。
 *
 * 返回键不再直接退出：专注中由 [MainActivity] 的 OnBackPressedCallback 拦截，
 * 先提示“专注中”，用户明确选择“放弃并退出”才会退出。
 */
@Composable
private fun TimerEntry(pomodoroViewModel: PomodoroViewModel) {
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

    AppShell(pomodoroViewModel)
}
