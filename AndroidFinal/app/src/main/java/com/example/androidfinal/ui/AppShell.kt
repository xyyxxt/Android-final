package com.example.androidfinal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.androidfinal.timer.PomodoroViewModel
import com.example.androidfinal.timer.TimerPhase
import com.example.androidfinal.timer.TimerStatus
import com.example.androidfinal.ui.plates.PlaceholderScreen
import com.example.androidfinal.ui.timer.TimerScreen

/**
 * 底部导航容器。
 *
 * 目前「专注」页是成员 A 的番茄钟；
 * 「任务 / 统计 / 设置」是留给成员 B/C/D 的占位页面，
 * 把对应的 [PlaceholderScreen] 换成自己的 Composable 即可。
 *
 * 专注锁（软锁）要求：专注进行中隐藏底部导航、禁用设置入口。
 * 如果成员 D 实现软锁，可以在 [AppShell] 里读取
 * PomodoroHolder.timer?.snapshot() 的 status，在 RUNNING 时隐藏底部导航。
 */
@Composable
fun AppShell() {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    // 在 AppShell 统一创建，切 tab 回来时不会重复创建 / 重新绑定。
    val pomodoroViewModel: PomodoroViewModel = viewModel()
    val snapshot by pomodoroViewModel.snapshot.collectAsState()
    // 专注进行中隐藏底部导航（专注锁软锁要求），避免边专注边切其他 tab。
    val lockNavigation =
        snapshot.status == TimerStatus.RUNNING && snapshot.phase == TimerPhase.FOCUS

    Scaffold(
        bottomBar = {
            if (lockNavigation) return@Scaffold
            Column(modifier = Modifier.navigationBarsPadding()) {
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    NavItem("专注", selected = selectedTab == 0) { selectedTab = 0 }
                    NavItem("任务", selected = selectedTab == 1) { selectedTab = 1 }
                    NavItem("统计", selected = selectedTab == 2) { selectedTab = 2 }
                    NavItem("设置", selected = selectedTab == 3) { selectedTab = 3 }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> TimerScreen(viewModel = pomodoroViewModel)
                1 -> PlaceholderScreen(
                    title = "任务",
                    description = "任务清单：添加 / 编辑 / 删除、预计番茄数、标记完成。\n\n" +
                        "成员 B/D 在这里换成自己的任务页面。\n" +
                        "页面里可用 PomodoroHolder.timer?.selectTask(taskId) 关联任务。"
                )
                2 -> PlaceholderScreen(
                    title = "统计",
                    description = "记录与统计：今日 / 本周 / 本月番茄数、图表、连续天数。\n\n" +
                        "成员 C 在这里换成自己的统计页面。\n" +
                        "用 PomodoroHolder.addEventListener 监听 FocusCompleted 写入记录。"
                )
                3 -> PlaceholderScreen(
                    title = "设置",
                    description = "设置页：三档时长、提示音 / 振动开关、白噪音、清空数据。\n\n" +
                        "成员 B/C/D 在这里换成自己的设置页面。\n" +
                        "三档时长与提示音 / 振动开关可直接复用 A 的 PomodoroHolder 与 PomodoroService.updateSettings。"
                )
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .weight(1f)
            .clickable(onClick = onClick),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

