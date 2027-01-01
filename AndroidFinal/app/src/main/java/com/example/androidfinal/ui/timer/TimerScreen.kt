package com.example.androidfinal.ui.timer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.androidfinal.timer.PomodoroService
import com.example.androidfinal.timer.PomodoroViewModel
import com.example.androidfinal.timer.TimerPhase
import com.example.androidfinal.timer.TimerSettings
import com.example.androidfinal.timer.TimerSnapshot
import com.example.androidfinal.timer.TimerStatus
import kotlinx.coroutines.delay

/**
 * 成员 A 的独立页面。
 *
 * 页面本身不创建 Scaffold，外层由 AppShell 的底部导航容器提供。
 */
@Composable
fun TimerScreen(
    viewModel: PomodoroViewModel = viewModel(),
    selectedTaskTitle: String? = null
) {
    val snapshot by viewModel.snapshot.collectAsState()
    val failureDialog by viewModel.failureDialog.collectAsState()
    val settings by viewModel.settings.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    val focusRunning =
        snapshot.status == TimerStatus.RUNNING && snapshot.phase == TimerPhase.FOCUS

    // 每 250ms 推一次当前时间，让 UI 重算剩余时间；通知由 Service 每秒更新。
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            viewModel.tickNow()
        }
    }

    val remaining = snapshot.remainingAt(viewModel.nowElapsedMs)
    val total = snapshot.totalMs.coerceAtLeast(1L)
    val progress = (1f - remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("番茄专注", style = MaterialTheme.typography.titleLarge)
            TextButton(
                onClick = { showSettings = !showSettings },
                enabled = !focusRunning
            ) {
                Text(if (showSettings) "返回" else "设置")
            }
        }
        Spacer(Modifier.height(8.dp))

        if (showSettings) {
            TimerSettingsPanel(
                settings = settings,
                onChange = viewModel::updateSettings,
                modifier = Modifier.fillMaxWidth()
            )
            return@Column
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = snapshot.phase.label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(260.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 18.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2, stroke / 2)
                drawArc(
                    color = Color(0xFFE0E0E0),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = phaseColor(snapshot.phase),
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = PomodoroService.formatDuration(remaining),
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = statusText(snapshot),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "本轮已完成 ${snapshot.completedFocusInCycle} / 4 颗专注",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = selectedTaskTitle?.let { "当前任务：$it" } ?: "未关联任务",
            style = MaterialTheme.typography.bodyMedium,
            color = if (selectedTaskTitle == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(24.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    if (snapshot.status == TimerStatus.RUNNING) viewModel.pause()
                    else viewModel.start()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = phaseColor(snapshot.phase)
                )
            ) {
                Text(
                    when (snapshot.status) {
                        TimerStatus.RUNNING -> "暂停"
                        TimerStatus.PAUSED -> "继续"
                        TimerStatus.IDLE -> "开始"
                    }
                )
            }
            OutlinedButton(onClick = { viewModel.reset() }) {
                Text("重置")
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "严格模式：专注中返回键已锁定；离开 App 会判本次失败，不写入记录",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
    }

    if (failureDialog) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("专注中") },
            text = { Text("检测到你在专注期间离开了 App，本次专注已失败，不写入记录，轮次已清零。") },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissFailureDialog() }) {
                    Text("知道了")
                }
            }
        )
    }
}

@Composable
private fun TimerSettingsPanel(
    settings: TimerSettings,
    onChange: (TimerSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(vertical = 16.dp)) {
        Text("三档时长（分钟）", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        MinuteSlider("专注", settings.focusMinutes) {
            onChange(settings.copy(focusMinutes = it))
        }
        MinuteSlider("短休", settings.shortBreakMinutes) {
            onChange(settings.copy(shortBreakMinutes = it))
        }
        MinuteSlider("长休", settings.longBreakMinutes) {
            onChange(settings.copy(longBreakMinutes = it))
        }
        Spacer(Modifier.height(16.dp))
        Text("提醒", style = MaterialTheme.typography.titleMedium)
        SwitchRow("提示音", settings.soundEnabled) {
            onChange(settings.copy(soundEnabled = it))
        }
        SwitchRow("振动", settings.vibrateEnabled) {
            onChange(settings.copy(vibrateEnabled = it))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "时长修改在下一次计时开始时生效；范围限制在 1–120 分钟。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MinuteSlider(label: String, value: Int, onValueChange: (Int) -> Unit) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label)
            Text("$value 分钟")
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt().coerceIn(1, 120)) },
            valueRange = 1f..120f,
            steps = 118
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun statusText(snapshot: TimerSnapshot): String = when (snapshot.status) {
    TimerStatus.RUNNING -> if (snapshot.phase == TimerPhase.FOCUS) "专注中" else "休息中"
    TimerStatus.PAUSED -> "已暂停"
    TimerStatus.IDLE -> "待开始"
}

private fun phaseColor(phase: TimerPhase): Color = when (phase) {
    TimerPhase.FOCUS -> Color(0xFFE85D45)
    TimerPhase.SHORT_BREAK -> Color(0xFF3FA06B)
    TimerPhase.LONG_BREAK -> Color(0xFF5B8DEF)
}
