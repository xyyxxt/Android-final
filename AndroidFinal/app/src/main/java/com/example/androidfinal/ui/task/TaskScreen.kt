package com.example.androidfinal.ui.task

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.androidfinal.task.TaskDraft
import com.example.androidfinal.task.TaskItem
import com.example.androidfinal.task.TaskViewModel
import com.example.androidfinal.timer.PomodoroViewModel
import com.example.androidfinal.timer.TimerPhase
import com.example.androidfinal.timer.TimerStatus

/**
 * 成员 B 的任务清单页面。
 *
 * 功能：
 *  - 任务增删改查；
 *  - 设置预计番茄数、查看已完成番茄数、手动标记完成；
 *  - 选择“当前专注任务”，与成员 A 的番茄钟保持联动。
 *
 * 页面不创建 Scaffold，底部导航由 AppShell 统一提供。
 */
@Composable
fun TaskScreen(
    pomodoroViewModel: PomodoroViewModel,
    modifier: Modifier = Modifier,
    viewModel: TaskViewModel = viewModel()
) {
    val tasks by viewModel.tasks.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val snapshot by pomodoroViewModel.snapshot.collectAsState()

    var editorOpen by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var deletingTask by remember { mutableStateOf<TaskItem?>(null) }

    val focusRunning =
        snapshot.phase == TimerPhase.FOCUS && snapshot.status == TimerStatus.RUNNING
    val selectedId = snapshot.taskId
    val selectedTask = tasks.firstOrNull { it.id == selectedId && !it.isCompleted }
    val pendingCount = tasks.count { !it.isCompleted }
    val completedCount = tasks.size - pendingCount

    // 关联的任务被删除 / 被标记完成后，自动解除番茄钟里的关联，避免悬空 taskId。
    LaunchedEffect(loaded, selectedId, tasks) {
        if (loaded && selectedId != null) {
            val task = tasks.firstOrNull { it.id == selectedId }
            if (task == null || task.isCompleted) {
                pomodoroViewModel.selectTask(null)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("任务清单", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "待办 $pendingCount · 已完成 $completedCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (focusRunning) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "专注中",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            CurrentTaskBanner(
                task = selectedTask,
                focusRunning = focusRunning
            )
            Spacer(Modifier.height(16.dp))

            if (!loaded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (tasks.isEmpty()) {
                EmptyTaskState()
            } else {
                tasks.forEach { task ->
                    TaskCard(
                        task = task,
                        isCurrent = task.id == selectedId,
                        focusRunning = focusRunning,
                        onToggleCompleted = { checked ->
                            viewModel.setCompleted(task.id, checked)
                            if (checked && task.id == selectedId) {
                                pomodoroViewModel.selectTask(null)
                            }
                        },
                        onSelect = {
                            pomodoroViewModel.selectTask(
                                if (task.id == selectedId) null else task.id
                            )
                        },
                        onEdit = {
                            editingTask = task
                            editorOpen = true
                        },
                        onDelete = { deletingTask = task }
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "严格模式：专注开始后返回键会被拦截；离开 App 会判本次专注失败。",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            // 给右下角的悬浮按钮留出空间。
            Spacer(Modifier.height(96.dp))
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingTask = null
                editorOpen = true
            },
            icon = { Text("＋", fontSize = 22.sp) },
            text = { Text("添加任务") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (editorOpen) {
        TaskEditorDialog(
            task = editingTask,
            onDismiss = { editorOpen = false },
            onSave = { draft ->
                val target = editingTask
                if (target == null) {
                    viewModel.addTask(draft)
                } else {
                    viewModel.updateTask(target.id, draft)
                }
                editorOpen = false
            }
        )
    }

    deletingTask?.let { task ->
        AlertDialog(
            onDismissRequest = { deletingTask = null },
            title = { Text("删除任务") },
            text = { Text("确定删除“${task.title}”吗？删除后无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (task.id == selectedId) {
                            pomodoroViewModel.selectTask(null)
                        }
                        viewModel.deleteTask(task.id)
                        deletingTask = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTask = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun CurrentTaskBanner(
    task: TaskItem?,
    focusRunning: Boolean
) {
    val hint = when {
        focusRunning -> "专注进行中，当前关联任务已锁定。"
        task != null -> "已关联，完成一次专注会自动把番茄数记到该任务。"
        else -> "在下方任务卡片上点“设为专注任务”即可关联。"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "当前专注任务",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = task?.title ?: "未选择任务",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun EmptyTaskState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "还没有任务",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "点右下角“添加任务”，创建你的第一项任务。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TaskCard(
    task: TaskItem,
    isCurrent: Boolean,
    focusRunning: Boolean,
    onToggleCompleted: (Boolean) -> Unit,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val currentTaskLocked = isCurrent && focusRunning
    val actionsEnabled = !currentTaskLocked

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isCurrent) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Checkbox(
                    checked = task.isCompleted,
                    onCheckedChange = onToggleCompleted,
                    enabled = actionsEnabled
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (task.isCompleted) {
                            TextDecoration.LineThrough
                        } else {
                            null
                        },
                        color = if (task.isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isCurrent) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "当前专注任务",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (task.note.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = task.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "预计 ${task.estimatedPomodoros} 个番茄",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "已完成 ${task.completedPomodoros} 个",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (task.isCompleted) {
                    Text(
                        text = "已标记完成",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    FilledTonalButton(
                        onClick = onSelect,
                        enabled = !focusRunning,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isCurrent) "取消关联" else "设为专注任务",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onEdit,
                    enabled = actionsEnabled,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("编辑")
                }
                TextButton(
                    onClick = onDelete,
                    enabled = actionsEnabled,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("删除")
                }
            }
        }
    }
}

@Composable
private fun TaskEditorDialog(
    task: TaskItem?,
    onDismiss: () -> Unit,
    onSave: (TaskDraft) -> Unit
) {
    var title by remember(task?.id) { mutableStateOf(task?.title.orEmpty()) }
    var note by remember(task?.id) { mutableStateOf(task?.note.orEmpty()) }
    var estimatedText by remember(task?.id) {
        mutableStateOf((task?.estimatedPomodoros ?: 1).toString())
    }
    var titleError by remember(task?.id) { mutableStateOf(false) }
    var estimatedError by remember(task?.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (task == null) "添加任务" else "编辑任务") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(TaskDraft.MAX_TITLE_LENGTH)
                        if (titleError && title.isNotBlank()) titleError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("任务名称") },
                    singleLine = true,
                    isError = titleError,
                    supportingText = if (titleError) {
                        { Text("请输入任务名称") }
                    } else {
                        null
                    }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(TaskDraft.MAX_NOTE_LENGTH) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("备注（可选）") },
                    minLines = 2,
                    maxLines = 4
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = estimatedText,
                    onValueChange = {
                        estimatedText = it.filter(Char::isDigit)
                            .take(2)
                        if (estimatedError) estimatedError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("预计番茄数") },
                    singleLine = true,
                    isError = estimatedError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = {
                        Text(
                            if (estimatedError) {
                                "请输入 1–${TaskDraft.MAX_ESTIMATED_POMODOROS} 之间的整数"
                            } else {
                                "1 个番茄 = 一次完整专注"
                            }
                        )
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val estimate = estimatedText.toIntOrNull()
                    titleError = title.isBlank()
                    estimatedError =
                        estimate == null || estimate !in 1..TaskDraft.MAX_ESTIMATED_POMODOROS
                    if (!titleError && !estimatedError) {
                        onSave(
                            TaskDraft(
                                title = title,
                                note = note,
                                estimatedPomodoros = estimate!!
                            )
                        )
                    }
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
