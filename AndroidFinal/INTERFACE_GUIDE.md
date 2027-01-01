# 成员 A 接口对接说明（给 C / D 看）

> 这份文档说明**在哪里接入、怎么调用、什么口径算数**。
> 只涉及 `app/src/main/java/com/example/androidfinal/timer/` 和 `ui/` 两部分。

## 0. 先看结论

成员 A 负责的番茄钟已经做完，对外只暴露一个接口对象：

```kotlin
PomodoroHolder.timer          // 控制计时（开始 / 暂停 / 重置 / 关联任务）
PomodoroHolder.addEventListener { event -> ... }   // 监听计时事件
```

**不要**直接 new `PomodoroService` 或直接改它的字段，统一走 `PomodoroHolder`。

## 1. 目录与入口

| 位置 | 作用 |
|---|---|
| `ui/AppShell.kt` | 底部导航容器，`MainActivity` 直接加载它 |
| `ui/timer/TimerScreen.kt` | A 的番茄钟页面（圆环 + 开始/暂停/重置 + 设置开关） |
| `ui/plates/PlaceholderScreen.kt` | 给「任务 / 统计 / 设置」三个 tab 的占位页 |
| `timer/PomodoroService.kt` | 前台服务：计时、通知、完成提醒 |
| `timer/PomodoroEngine.kt` | 纯逻辑状态机（25/5/15、每 4 颗长休） |
| `timer/TimerModels.kt` | `TimerSnapshot`、`TimerEvent`、`PomodoroTimer` 接口定义 |
| `timer/PomodoroHolder.kt` | UI 与 Service 之间的桥 |
| `timer/PomodoroPrefs.kt` | 设置与计时状态的本地存储 |

### 底部导航怎么替换

`ui/AppShell.kt` 的 `when (selectedTab)` 里：

```kotlin
0 -> TimerScreen(viewModel = pomodoroViewModel)   // 专注，A 已经做好
1 -> PlaceholderScreen("任务", "...")              // ← 成员 B/D 换成自己的 TaskScreen()
2 -> PlaceholderScreen("统计", "...")              // ← 成员 C 换成自己的 StatsScreen()
3 -> PlaceholderScreen("设置", "...")              // ← 成员 B/C/D 换成自己的 SettingsScreen()
```

注意：`TimerScreen` 是成员 A 的页面，**不要**在它上面再包一层 `Scaffold`；底部导航由 `AppShell` 统一提供。

## 2. 成员 C：记录与统计

### 2.1 在哪里接

在统计页所在的 `ViewModel` / `Screen` 里订阅事件：

```kotlin
val listener: (TimerEvent) -> Unit = { event ->
    if (event is TimerEvent.FocusCompleted) {
        // 写一条专注记录
        recordDao.insert(
            FocusRecord(
                durationMs = event.durationMs,
                taskId = event.taskId,
                finishedAt = <当前系统时间>   // 见下方说明
            )
        )
    }
}

DisposableEffect(Unit) {
    PomodoroHolder.addEventListener(listener)
    onDispose { PomodoroHolder.removeEventListener(listener) }
}
```

### 2.2 事件类型

| 事件 | 什么时候发 | C 要不要写记录 |
|---|---|---|
| `TimerEvent.FocusCompleted(durationMs, taskId, finishedAtElapsedMs)` | 一颗专注**正常走到 0** | **要写** |
| `TimerEvent.BreakCompleted(phase, durationMs, taskId)` | 短休/长休结束 | 不写（可用来刷新 UI） |
| `TimerEvent.Abandoned(phase, reason)` | 重置 / 专注中切出 App | 不写 |

> 口径（PPT 第 5 页）：**只统计完成的番茄；暂停、重置、失败都不入账。**

### 2.3 注意 `finishedAtElapsedMs`

`FocusCompleted.finishedAtElapsedMs` 是 `SystemClock.elapsedRealtime()` 的毫秒值，
**不是** `System.currentTimeMillis()`，不能直接当“时间戳”存。写记录时用当前系统时间即可：

```kotlin
val finishedAt = System.currentTimeMillis()
```

### 2.4 连续天数 / 今日统计

没有额外接口，直接用你本地数据库里的记录算即可：
- 当日：`finishedAt` 在当天 00:00～24:00
- 本周 / 本月：同理按自然周 / 自然月
- 连续天数：从今天往前数有记录的自然日

## 3. 成员 D：任务 / UI / 任务关联

### 3.1 关联任务

```kotlin
PomodoroHolder.timer?.selectTask(taskId)   // 传任务 ID；传 null 表示取消关联
```

- 关联后，完成事件里的 `taskId` 会带上这个值，成员 C 就能把记录挂到任务上。
- 当前 `TimerSnapshot.taskId` 也能读到；任务模块可据此显示“专注中”。
- A 不做任务选择 UI，你们在自己的任务列表里调用 `selectTask` 即可。

### 3.2 读取计时状态

```kotlin
val snapshot = PomodoroHolder.timer?.snapshot()
```

`TimerSnapshot` 字段：

| 字段 | 含义 |
|---|---|
| `phase` | `FOCUS` / `SHORT_BREAK` / `LONG_BREAK` |
| `status` | `IDLE` / `RUNNING` / `PAUSED` |
| `remainingMs` | 剩余毫秒（RUNNING 时用 `remainingAt(now)` 实时算） |
| `totalMs` | 当前阶段总时长 |
| `completedFocusInCycle` | 本轮已完成专注颗数 0..3（第 4 颗后进长休） |
| `taskId` | 当前关联任务 |
| `endAtElapsedMs` | RUNNING 时的结束时间戳 |

### 3.3 控制计时

```kotlin
val timer = PomodoroHolder.timer
timer?.start()               // 开始 / 继续
timer?.pause()               // 暂停
timer?.reset()               // 放弃当前专注，轮次清零，回到 25:00 待开始
timer?.abandonBecauseLeftApp()   // 一般不需要你们调，MainActivity 已处理
```

### 3.4 专注锁（软锁）的配合点

`AppShell` 里底部导航是一直显示的。如果要做“专注中隐藏底部导航 / 禁用设置入口”，
可以在 `AppShell` 里读状态并隐藏：

```kotlin
val snapshot by pomodoroViewModel.snapshot.collectAsState()
val focusing = snapshot.status == TimerStatus.RUNNING && snapshot.phase == TimerPhase.FOCUS
// focusing 时隐藏 bottomBar
```

“专注中按返回键弹确认框”也归你们的页面处理，确认框里的“放弃”就调 `timer?.reset()`。

## 4. 设置项

A 的三档时长、提示音、振动开关已经做好并持久化（`PomodoroPrefs`）：

```kotlin
// 读取
val settings = PomodoroPrefs.loadSettings(context)
// 修改（会自动保存 + 立刻作用到引擎）
PomodoroHolder.service?.updateSettings(settings.copy(focusMinutes = 30))
```

注意规则：**时长修改在下一次计时开始时生效**（运行中不会改变当前这一颗的时长），
和 PPT 第 6、9 页一致。

如果设置页由你们来做，直接调上面的 `updateSettings` 即可，不要自己再写一份存储。

## 5. 不要改的东西

- `PomodoroService` 的计时逻辑和 `PomodoroEngine` 的 25/5/15 规则
- `TimerSnapshot` / `TimerEvent` 的字段（要加字段先和 A 说）
- 专注失败判定：`MainActivity` 里的 `ON_STOP` 监听（切出 App 判失败）
- 通知栏倒计时

## 6. 快速自测

1. 打开 App → 底部 4 个 tab 都在；点「任务 / 统计 / 设置」能看到占位页
2. 点「专注」→ 开始 → 切到别的 tab 再回来 → 计时还在继续
3. 等一颗专注走完（设置里把专注改成 1 分钟）→ 成员 C 的监听应收到 `FocusCompleted`
4. 专注中点 Home 再回来 → 有“本次专注已失败”弹窗，且没有 `FocusCompleted` 事件
