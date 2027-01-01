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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.androidfinal.record.RecordViewModel
import com.example.androidfinal.task.TaskViewModel
import com.example.androidfinal.timer.PomodoroViewModel
import com.example.androidfinal.timer.TimerPhase
import com.example.androidfinal.timer.TimerStatus
import com.example.androidfinal.ui.plates.PlaceholderScreen
import com.example.androidfinal.ui.stats.StatsScreen
import com.example.androidfinal.ui.task.TaskScreen
import com.example.androidfinal.ui.timer.TimerScreen

/**
 * 底部导航容器。
 *
 * 「专注」页是成员 A 的番茄钟，「任务」页是成员 B 的任务清单；
 * 「统计 / 设置」仍保留给成员 C/D 替换占位页面。
 *
 * 严格模式（专注锁）：
 *  - 专注进行中隐藏底部导航，并强制回到专注页；
 *  - 返回键拦截与“专注中”弹窗由 MainActivity 统一处理；
 *  - 专注页里的设置入口也会禁用。
 */
@Composable
fun AppShell(pomodoroViewModel: PomodoroViewModel) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    val snapshot by pomodoroViewModel.snapshot.collectAsState()
    // 任务 ViewModel 提升到这里，专注页也能显示当前关联任务的名称，
    // 同时保证切 tab 时任务数据不会重复加载。
    val taskViewModel: TaskViewModel = viewModel()
    val recordViewModel: RecordViewModel = viewModel()
    val tasks by taskViewModel.tasks.collectAsState()
    val selectedTaskTitle = tasks
        .firstOrNull { it.id == snapshot.taskId && !it.isCompleted }
        ?.title
    // 专注进行中隐藏底部导航，避免边专注边切其他 tab。
    val lockNavigation =
        snapshot.status == TimerStatus.RUNNING && snapshot.phase == TimerPhase.FOCUS

    // 如果休息结束自动开始下一颗专注时用户恰好停在别的 tab，立刻拉回专注页。
    LaunchedEffect(lockNavigation) {
        if (lockNavigation) selectedTab = 0
    }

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
                0 -> TimerScreen(
                    viewModel = pomodoroViewModel,
                    selectedTaskTitle = selectedTaskTitle
                )
                1 -> TaskScreen(
                    pomodoroViewModel = pomodoroViewModel,
                    viewModel = taskViewModel
                )
                2 -> StatsScreen(
                    recordViewModel = recordViewModel,
                    tasks = tasks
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

