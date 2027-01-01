package com.example.androidfinal.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.androidfinal.record.CalendarDay
import com.example.androidfinal.record.FocusRecord
import com.example.androidfinal.record.PeriodStats
import com.example.androidfinal.record.RecordViewModel
import com.example.androidfinal.record.StatsCalculator
import com.example.androidfinal.record.TaskShare
import com.example.androidfinal.task.TaskItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class StatsPeriod(val label: String) {
    WEEK("周"),
    MONTH("月"),
    YEAR("年")
}

private data class ChartBar(
    val key: Long,
    val count: Int,
    val focusMs: Long
)

private data class RecordDayGroup(
    val dayStartMs: Long,
    val records: List<FocusRecord>
)

private val SharePalette = listOf(
    Color(0xFF5B8DEF),
    Color(0xFFE85D45),
    Color(0xFF3FA06B),
    Color(0xFFF2B84B),
    Color(0xFF8E7CC3),
    Color(0xFF4FB3BF),
    Color(0xFFD97BA6),
    Color(0xFF7E8BA3)
)

/** 专注统计页：概览、日历、趋势图和任务占比。 */
@Composable
fun StatsScreen(
    recordViewModel: RecordViewModel,
    tasks: List<TaskItem>,
    modifier: Modifier = Modifier
) {
    val summary by recordViewModel.summary.collectAsState()
    val records by recordViewModel.records.collectAsState()
    val loaded by recordViewModel.loaded.collectAsState()
    var period by remember { mutableStateOf(StatsPeriod.WEEK) }
    var showRecordsSheet by remember { mutableStateOf(false) }
    var detailDay by remember { mutableStateOf<CalendarDay?>(null) }
    val initialCalendar = remember { Calendar.getInstance() }
    var calendarYear by remember { mutableStateOf(initialCalendar.get(Calendar.YEAR)) }
    var calendarMonth by remember { mutableStateOf(initialCalendar.get(Calendar.MONTH) + 1) }
    LaunchedEffect(Unit) { recordViewModel.refresh() }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp)
    ) {
        Text("专注统计", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(14.dp))
        if (!loaded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            OverviewCard(
                today = summary.today,
                week = summary.week,
                month = summary.month,
                streakDays = summary.streakDays
            )
            Spacer(Modifier.height(12.dp))
            if (records.isEmpty()) {
                EmptyStatsCard()
            } else {
                CalendarCard(
                    records = records,
                    year = calendarYear,
                    month = calendarMonth,
                    onYearMonthChange = { newYear, newMonth ->
                        calendarYear = newYear
                        calendarMonth = newMonth
                    },
                    selectedDayStartMs = detailDay?.dayStartMs,
                    onDayClick = { day -> detailDay = day },
                    onShowAllRecords = { showRecordsSheet = true }
                )
                Spacer(Modifier.height(12.dp))
                val todayStart = remember { StatsCalculator.startOfDay(System.currentTimeMillis()) }
                val currentMonthStart = remember {
                    StatsCalculator.startOfMonth(System.currentTimeMillis())
                }
                val bars: List<ChartBar>
                val axisLabels: List<String>
                val shares: List<TaskShare>
                val periodStats: PeriodStats
                val periodLabel: String
                val highlightKey: Long
                val chartHint: String
                when (period) {
                    StatsPeriod.WEEK -> {
                        bars = summary.weekBuckets.map {
                            ChartBar(it.dayStartMs, it.count, it.focusMs)
                        }
                        axisLabels = listOf("一", "二", "三", "四", "五", "六", "日")
                        shares = summary.weekTaskShares
                        periodStats = summary.week
                        periodLabel = "本周"
                        highlightKey = todayStart
                        chartHint = "点击柱子查看明细"
                    }
                    StatsPeriod.MONTH -> {
                        bars = summary.monthBuckets.map {
                            ChartBar(it.dayStartMs, it.count, it.focusMs)
                        }
                        val dayCount = summary.monthBuckets.size
                        axisLabels = summary.monthBuckets.indices.map { index ->
                            val day = index + 1
                            if (day == 1 || day % 5 == 0 || day == dayCount) {
                                day.toString()
                            } else {
                                ""
                            }
                        }
                        shares = summary.monthTaskShares
                        periodStats = summary.month
                        periodLabel = "本月"
                        highlightKey = todayStart
                        chartHint = "点击柱子查看明细"
                    }
                    StatsPeriod.YEAR -> {
                        bars = summary.yearBuckets.map {
                            ChartBar(it.monthStartMs, it.count, it.focusMs)
                        }
                        axisLabels = (1..12).map { it.toString() }
                        shares = summary.yearTaskShares
                        periodStats = summary.year
                        periodLabel = "本年"
                        highlightKey = currentMonthStart
                        chartHint = "点击柱子跳转月份"
                    }
                }
                TrendCard(
                    period = period,
                    onPeriodChange = { period = it },
                    bars = bars,
                    axisLabels = axisLabels,
                    highlightKey = highlightKey,
                    periodStats = periodStats,
                    periodLabel = periodLabel,
                    chartHint = chartHint,
                    onBarClick = { index ->
                        val bar = bars.getOrNull(index)
                        if (bar != null && bar.focusMs > 0L) {
                            when (period) {
                                StatsPeriod.WEEK, StatsPeriod.MONTH -> {
                                    val calendar = Calendar.getInstance().apply {
                                        timeInMillis = bar.key
                                    }
                                    detailDay = CalendarDay(
                                        dayStartMs = bar.key,
                                        dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH),
                                        count = bar.count,
                                        focusMs = bar.focusMs
                                    )
                                }
                                StatsPeriod.YEAR -> {
                                    val calendar = Calendar.getInstance().apply {
                                        timeInMillis = bar.key
                                    }
                                    calendarYear = calendar.get(Calendar.YEAR)
                                    calendarMonth = calendar.get(Calendar.MONTH) + 1
                                }
                            }
                        }
                    }
                )
                Spacer(Modifier.height(12.dp))
                TaskShareCard(
                    periodLabel = periodLabel,
                    shares = shares,
                    taskTitle = { taskId -> taskTitle(tasks, taskId) }
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (showRecordsSheet) {
        RecordsSheet(
            records = records,
            taskTitle = { taskId -> taskTitle(tasks, taskId) },
            onDismiss = { showRecordsSheet = false }
        )
    }
    detailDay?.let { day ->
        DayDetailSheet(
            day = day,
            records = records,
            taskTitle = { taskId -> taskTitle(tasks, taskId) },
            onDismiss = { detailDay = null }
        )
    }
}

/** 今日 / 本周 / 本月概览和连续专注天数。 */
@Composable
private fun OverviewCard(
    today: PeriodStats,
    week: PeriodStats,
    month: PeriodStats,
    streakDays: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryColumn(label = "今日", stats = today, modifier = Modifier.weight(1f))
                SummaryColumn(label = "本周", stats = week, modifier = Modifier.weight(1f))
                SummaryColumn(label = "本月", stats = month, modifier = Modifier.weight(1f))
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("连续专注", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = streakDays.toString(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "天",
                        modifier = Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** 概览中的单列数据。 */
@Composable
private fun SummaryColumn(
    label: String,
    stats: PeriodStats,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = stats.pomodoroCount.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "颗",
                modifier = Modifier.padding(bottom = 3.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = formatDurationCompact(stats.totalFocusMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** 专注日历卡片，底部带全部记录入口。 */
@Composable
private fun CalendarCard(
    records: List<FocusRecord>,
    year: Int,
    month: Int,
    onYearMonthChange: (Int, Int) -> Unit,
    selectedDayStartMs: Long?,
    onDayClick: (CalendarDay) -> Unit,
    onShowAllRecords: () -> Unit
) {
    val monthData = remember(records, year, month) {
        StatsCalculator.calendarMonth(records, year, month)
    }
    val todayStart = remember { StatsCalculator.startOfDay(System.currentTimeMillis()) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("专注日历", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonthNavButton(text = "‹", onClick = {
                        if (month == 1) {
                            onYearMonthChange(year - 1, 12)
                        } else {
                            onYearMonthChange(year, month - 1)
                        }
                    })
                    Text(
                        text = "${year}年${month}月",
                        modifier = Modifier.padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.labelLarge
                    )
                    MonthNavButton(text = "›", onClick = {
                        if (month == 12) {
                            onYearMonthChange(year + 1, 1)
                        } else {
                            onYearMonthChange(year, month + 1)
                        }
                    })
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            val cells: List<CalendarDay?> = remember(monthData) {
                val padded = ArrayList<CalendarDay?>(
                    monthData.leadingBlanks + monthData.daysInMonth
                )
                repeat(monthData.leadingBlanks) { padded.add(null) }
                padded.addAll(monthData.days)
                while (padded.size % 7 != 0) padded.add(null)
                padded
            }
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { cell ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (cell != null) {
                                DayCell(
                                    day = cell,
                                    isToday = cell.dayStartMs == todayStart,
                                    isSelected = cell.dayStartMs == selectedDayStartMs,
                                    onClick = { onDayClick(cell) }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onShowAllRecords)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "全部专注记录",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${records.size} 条",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** 某天专注明细的底部抽屉。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDetailSheet(
    day: CalendarDay,
    records: List<FocusRecord>,
    taskTitle: (Long?) -> String,
    onDismiss: () -> Unit
) {
    val dayRecords = remember(records, day.dayStartMs) {
        StatsCalculator.recordsOnDay(records, day.dayStartMs)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = formatDayTitle(day.dayStartMs),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (day.count > 0) {
                    "${day.count} 颗 · ${formatDuration(day.focusMs)}"
                } else {
                    "这一天没有完成的番茄"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (dayRecords.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    itemsIndexed(dayRecords) { index, record ->
                        Spacer(Modifier.height(12.dp))
                        RecordRow(record = record, taskTitle = taskTitle)
                        if (index != dayRecords.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthNavButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** 日历格子：日期、当天颗数，按数量分级着色。 */
@Composable
private fun DayCell(
    day: CalendarDay,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isHeavy = day.count >= 4
    val background = when {
        isSelected || isHeavy -> MaterialTheme.colorScheme.primary
        day.count >= 2 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        day.count == 1 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else -> Color.Transparent
    }
    val contentColor = when {
        isSelected || isHeavy -> MaterialTheme.colorScheme.onPrimary
        day.count > 0 -> MaterialTheme.colorScheme.onPrimaryContainer
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = day.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday || day.count > 0) FontWeight.Bold else FontWeight.Normal,
                color = contentColor,
                lineHeight = 14.sp
            )
            if (day.count > 0) {
                Text(
                    text = "${day.count}颗",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

/** 专注时长趋势卡片（周 / 月 / 年）。 */
@Composable
private fun TrendCard(
    period: StatsPeriod,
    onPeriodChange: (StatsPeriod) -> Unit,
    bars: List<ChartBar>,
    axisLabels: List<String>,
    highlightKey: Long,
    periodStats: PeriodStats,
    periodLabel: String,
    chartHint: String,
    onBarClick: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("专注时长趋势", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$periodLabel ${periodStats.pomodoroCount} 颗 · " +
                            formatDuration(periodStats.totalFocusMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                PeriodToggle(period = period, onPeriodChange = onPeriodChange)
            }
            Spacer(Modifier.height(16.dp))
            FocusBarChart(
                bars = bars,
                highlightKey = highlightKey,
                onBarClick = onBarClick,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            ChartAxisLabels(labels = axisLabels)
            Spacer(Modifier.height(6.dp))
            Text(
                text = chartHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PeriodToggle(
    period: StatsPeriod,
    onPeriodChange: (StatsPeriod) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(2.dp)
    ) {
        StatsPeriod.entries.forEach { option ->
            val selected = option == period
            Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.clickable { onPeriodChange(option) }
            ) {
                Text(
                    text = option.label,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

/** 柱状图绘制与点击回调。 */
@Composable
private fun FocusBarChart(
    bars: List<ChartBar>,
    highlightKey: Long,
    onBarClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val outline = MaterialTheme.colorScheme.outlineVariant
    val maxValue = bars.maxOfOrNull { it.focusMs }?.coerceAtLeast(1L) ?: 1L
    val hasData = bars.any { it.focusMs > 0L }
    Box(
        modifier = modifier
            .height(170.dp)
            .pointerInput(bars) {
                detectTapGestures { offset ->
                    if (bars.isNotEmpty()) {
                        val slot = size.width.toFloat() / bars.size
                        val index = (offset.x / slot).toInt().coerceIn(0, bars.lastIndex)
                        onBarClick(index)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baselineY = size.height - 1.dp.toPx()
            drawLine(
                color = outline,
                start = Offset(0f, baselineY),
                end = Offset(size.width, baselineY),
                strokeWidth = 1.dp.toPx()
            )
            if (bars.isEmpty()) return@Canvas
            val slot = size.width / bars.size
            val barWidth = (slot * 0.6f).coerceIn(6.dp.toPx(), 18.dp.toPx())
            val maxBarHeight = size.height - 6.dp.toPx()
            val cornerRadius = (barWidth / 2f).coerceAtMost(5.dp.toPx())
            bars.forEachIndexed { index, bar ->
                if (bar.focusMs <= 0L) return@forEachIndexed
                val ratio = bar.focusMs.toFloat() / maxValue.toFloat()
                val barHeight = (maxBarHeight * ratio).coerceAtLeast(3.dp.toPx())
                val left = index * slot + (slot - barWidth) / 2f
                val top = baselineY - barHeight
                val path = Path().apply {
                    moveTo(left, baselineY)
                    lineTo(left, top + cornerRadius)
                    quadraticBezierTo(left, top, left + cornerRadius, top)
                    lineTo(left + barWidth - cornerRadius, top)
                    quadraticBezierTo(left + barWidth, top, left + barWidth, top + cornerRadius)
                    lineTo(left + barWidth, baselineY)
                    close()
                }
                drawPath(
                    path = path,
                    color = if (bar.key == highlightKey) primary else primaryContainer
                )
            }
        }
        if (!hasData) {
            Text(
                text = "还没有完成的番茄",
                modifier = Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChartAxisLabels(labels: List<String>) {
    Row(modifier = Modifier.fillMaxWidth()) {
        labels.forEach { label ->
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** 任务占比卡片（环形图 + 图例）。 */
@Composable
private fun TaskShareCard(
    periodLabel: String,
    shares: List<TaskShare>,
    taskTitle: (Long?) -> String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("任务占比 · $periodLabel", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            if (shares.isEmpty()) {
                Text(
                    text = "${periodLabel}还没有完成的番茄",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val totalMs = shares.sumOf { it.focusMs }.coerceAtLeast(1L)
                val totalCount = shares.sumOf { it.count }
                val sliceColors = shares.indices.map { SharePalette[it % SharePalette.size] }
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    DonutChart(
                        shares = shares,
                        colors = sliceColors,
                        totalCount = totalCount,
                        modifier = Modifier.size(160.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                shares.forEachIndexed { index, share ->
                    val fraction = (share.focusMs.toFloat() / totalMs.toFloat())
                        .coerceIn(0f, 1f)
                    val percentText = String.format(Locale.getDefault(), "%.0f%%", fraction * 100f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(sliceColors[index])
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = taskTitle(share.taskId),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$percentText · ${share.count} 颗",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/** 环形图绘制。 */
@Composable
private fun DonutChart(
    shares: List<TaskShare>,
    colors: List<Color>,
    totalCount: Int,
    modifier: Modifier = Modifier
) {
    val totalMs = shares.sumOf { it.focusMs }.coerceAtLeast(1L)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val countColor = MaterialTheme.colorScheme.primary
    val unitColor = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 22.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )
            val gap = if (shares.size > 1) 2f else 0f
            var startAngle = -90f
            shares.forEachIndexed { index, share ->
                val sweep = 360f * share.focusMs.toFloat() / totalMs.toFloat()
                if (sweep > 0f) {
                    val drawSweep = if (sweep > gap * 2f) sweep - gap else sweep
                    drawArc(
                        color = colors[index % colors.size],
                        startAngle = startAngle,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )
                }
                startAngle += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = totalCount.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = countColor
            )
            Text(
                text = "颗",
                style = MaterialTheme.typography.labelSmall,
                color = unitColor
            )
        }
    }
}

/** 全部专注记录的底部抽屉（按天分组）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordsSheet(
    records: List<FocusRecord>,
    taskTitle: (Long?) -> String,
    onDismiss: () -> Unit
) {
    val groups = remember(records) { groupRecordsByDay(records) }
    val totalFocusMs = remember(records) { records.sumOf { it.durationMs } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("全部专注记录", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "共 ${records.size} 条 · 累计 ${formatDuration(totalFocusMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
            ) {
                groups.forEach { group ->
                    item {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatDayTitle(group.dayStartMs),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${group.records.size} 颗",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    itemsIndexed(group.records) { index, record ->
                        RecordRow(record = record, taskTitle = taskTitle)
                        if (index != group.records.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                        }
                    }
                    item {
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

/** 单条专注记录行。 */
@Composable
private fun RecordRow(
    record: FocusRecord,
    taskTitle: (Long?) -> String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = taskTitle(record.taskId),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatFinishedAt(record.finishedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatDuration(record.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** 无记录时的空状态。 */
@Composable
private fun EmptyStatsCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("还没有专注记录", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "去「专注」页完成一颗番茄",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun taskTitle(tasks: List<TaskItem>, taskId: Long?): String {
    if (taskId == null) return "未关联任务"
    return tasks.firstOrNull { it.id == taskId }?.title ?: "已删除任务"
}

private fun groupRecordsByDay(records: List<FocusRecord>): List<RecordDayGroup> {
    val sorted = records.sortedWith(
        compareByDescending<FocusRecord> { it.finishedAt }
            .thenByDescending { it.id }
    )
    val groups = LinkedHashMap<Long, MutableList<FocusRecord>>()
    for (record in sorted) {
        val dayStart = StatsCalculator.startOfDay(record.finishedAt)
        groups.getOrPut(dayStart) { mutableListOf() }.add(record)
    }
    return groups.map { (dayStart, list) -> RecordDayGroup(dayStart, list) }
}

private fun formatFinishedAt(timestampMs: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestampMs))

private fun formatDayTitle(dayStartMs: Long): String =
    SimpleDateFormat("yyyy年M月d日", Locale.getDefault()).format(Date(dayStartMs))

private fun formatDurationCompact(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000L
    if (totalMinutes <= 0L) return if (durationMs > 0L) "不到 1 分钟" else "0 分钟"
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}时${minutes}分"
        hours > 0L -> "${hours}时"
        else -> "${minutes}分钟"
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000L
    if (totalMinutes <= 0L) return if (durationMs > 0L) "不到 1 分钟" else "0 分钟"
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours} 小时 ${minutes} 分钟"
        hours > 0L -> "${hours} 小时"
        else -> "${minutes} 分钟"
    }
}
