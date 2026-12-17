@file:OptIn(ExperimentalMaterial3Api::class)

package com.lyon.justtodo.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.RepeatRule
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskHistory
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.model.TaskStatusRules
import com.lyon.justtodo.domain.reminder.ReminderTime
import com.lyon.justtodo.ui.home.isOverdue
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.DividerColor
import com.lyon.justtodo.ui.theme.ErrorRed
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.PriorityStyle
import com.lyon.justtodo.ui.theme.SuccessGreen
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub
import com.lyon.justtodo.ui.theme.Violet
import com.lyon.justtodo.ui.theme.WarningOrange
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * 任务详情页（T40 / T42）。
 *
 * 展示标题、状态切换控件、全部字段（分类、优先级、到期/完成时间、提醒、备注）
 * 以及历史时间线；右上角提供编辑与删除入口。
 *
 * @param notificationsAllowed 系统是否已授予通知权限，false 时提示「通知已关闭」
 * @param exactAlarmAvailable 系统是否允许精确闹钟，false 时提示「提醒可能延迟」
 */
@Composable
fun TaskDetailScreen(
    viewModel: TaskDetailViewModel,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
    notificationsAllowed: Boolean = true,
    exactAlarmAvailable: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.deleted) {
        if (state.deleted) onDeleted()
    }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.clearMessage()
    }

    Scaffold(
        modifier = modifier,
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "任务详情",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMain,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = TextMain,
                        )
                    }
                },
                actions = {
                    val task = state.task
                    if (task != null) {
                        IconButton(onClick = { onEdit(task.id) }) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "编辑",
                                tint = Indigo,
                            )
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "删除",
                                tint = TextSub,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
            )
        },
    ) { padding ->
        val task = state.task
        when {
            state.loading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Indigo)
            }

            task == null -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "任务不存在或已被删除", color = TextSub, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onBack) {
                        Text(text = "返回", color = Indigo, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            else -> DetailContent(
                state = state,
                task = task,
                padding = padding,
                notificationsAllowed = notificationsAllowed,
                exactAlarmAvailable = exactAlarmAvailable,
                onStatusChange = viewModel::setStatus,
            )
        }
    }

    if (showDeleteConfirm) {
        val title = state.task?.title ?: "任务"
        val repeating = state.task?.repeatRule != null
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CardBg,
            title = { Text(text = "删除任务", color = TextMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (repeating) {
                        "「$title」是定期任务。只删除这一次，还是连同之后尚未完成的实例一起删除？已完成的实例会保留。"
                    } else {
                        "确定删除「$title」吗？删除后可在首页撤销恢复。"
                    },
                    color = TextSub,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.delete()
                    }
                ) {
                    Text(
                        text = if (repeating) "仅本次" else "删除",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                if (repeating) {
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            viewModel.deleteWithFuture()
                        }
                    ) {
                        Text(
                            text = "本次及未来",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(text = "取消", color = TextSub)
                    }
                }
            },
        )
    }
}

@Composable
private fun DetailContent(
    state: TaskDetailUiState,
    task: Task,
    padding: androidx.compose.foundation.layout.PaddingValues,
    notificationsAllowed: Boolean,
    exactAlarmAvailable: Boolean,
    onStatusChange: (Int) -> Unit,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        StatusCard(task = task, onStatusChange = onStatusChange)
        InfoCard(
            task = task,
            category = state.categories.firstOrNull { it.id == task.categoryId },
            defaultRemindOffsetMin = state.defaultRemindOffsetMin,
            notificationEnabled = state.notificationEnabled,
            notificationsAllowed = notificationsAllowed,
            exactAlarmAvailable = exactAlarmAvailable,
            nowMillis = nowMillis,
            nextOccurrenceAt = state.nextOccurrenceAt,
        )
        HistorySection(history = state.history, categoryNames = state.categoryNames)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatusCard(task: Task, onStatusChange: (Int) -> Unit) {
    val statuses = TaskStatusRules.ALL_STATUSES
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = task.title,
                color = if (task.isCompleted) TextSub else TextMain,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 28.sp,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
            )
            Text(text = "任务状态", color = TextSub, fontSize = 12.sp)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                statuses.forEachIndexed { index, status ->
                    val selected = task.status == status
                    val enabled = selected || TaskStatusRules.canTransition(task.status, status)
                    SegmentedButton(
                        selected = selected,
                        onClick = { if (!selected && enabled) onStatusChange(status) },
                        enabled = enabled,
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = statuses.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = Indigo,
                            activeContentColor = Color.White,
                            activeBorderColor = Indigo,
                            inactiveContainerColor = CardBg,
                            inactiveContentColor = TextMain,
                            inactiveBorderColor = DividerColor,
                            disabledInactiveContainerColor = CardBg,
                            disabledInactiveContentColor = TextSub.copy(alpha = 0.45f),
                            disabledInactiveBorderColor = DividerColor.copy(alpha = 0.6f),
                        ),
                    ) {
                        Text(text = TaskStatusRules.labelOf(status), fontSize = 13.sp)
                    }
                }
            }
            Text(
                text = when (task.status) {
                    TaskStatus.NOT_STARTED -> "可开始任务（进行中），或直接标记为已完成"
                    TaskStatus.IN_PROGRESS -> "完成后会记录完成时间"
                    TaskStatus.COMPLETED -> "重开后将回到进行中，并清空完成时间"
                    else -> ""
                },
                color = TextSub,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun InfoCard(
    task: Task,
    category: Category?,
    defaultRemindOffsetMin: Int,
    notificationEnabled: Boolean,
    notificationsAllowed: Boolean,
    exactAlarmAvailable: Boolean,
    nowMillis: Long,
    nextOccurrenceAt: Long?,
) {
    val overdue = isOverdue(task.isCompleted, task.dueAt, nowMillis)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoRow(label = "分类") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (category != null) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(category.color))
                        )
                        Text(text = category.name, color = TextMain, fontSize = 14.sp)
                    } else {
                        Text(text = "未分类", color = TextSub, fontSize = 14.sp)
                    }
                }
            }
            InfoRow(label = "优先级") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(PriorityStyle.colorOf(task.priority))
                    )
                    Text(
                        text = PriorityStyle.labelOf(task.priority),
                        color = TextMain,
                        fontSize = 14.sp,
                    )
                }
            }
            InfoRow(label = "到期时间") {
                val dueAt = task.dueAt
                if (dueAt == null) {
                    Text(text = "无到期时间", color = TextSub, fontSize = 14.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = formatFullDateTime(dueAt),
                                color = if (overdue) ErrorRed else TextMain,
                                fontSize = 14.sp,
                            )
                            if (overdue) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = ErrorRed.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        text = "已逾期",
                                        color = ErrorRed,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        if (overdue) {
                            Text(text = "已超过到期时间，尚未完成", color = ErrorRed, fontSize = 12.sp)
                        }
                    }
                }
            }
            // 重复（EF-1）：显示规则的中文描述与下一实例；不重复的任务不展示
            RepeatRule.parse(task.repeatRule)?.let { rule ->
                InfoRow(label = "重复") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = Indigo,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(text = rule.describe(), color = TextMain, fontSize = 14.sp)
                        }
                        val nextAt = nextOccurrenceAt
                        Text(
                            text = when {
                                nextAt != null -> "下一次：${formatFullDateTime(nextAt)}"
                                task.isCompleted -> "暂无未完成的后续实例"
                                else -> "完成后自动生成下一次并排好提醒"
                            },
                            color = TextSub,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            InfoRow(label = "完成时间") {
                val completedAt = task.completedAt
                Text(
                    text = if (completedAt != null) formatFullDateTime(completedAt) else "未完成",
                    color = if (completedAt != null) TextMain else TextSub,
                    fontSize = 14.sp,
                )
            }
            InfoRow(label = "提醒") {
                val reminderActive = !task.isCompleted && task.dueAt != null
                val notificationsOn = notificationEnabled && notificationsAllowed
                val summary = when {
                    task.isCompleted -> "任务已完成，不再提醒"
                    task.dueAt == null -> "未设置到期时间，不提醒"
                    else -> "${remindOffsetText(task.remindOffsetMin, defaultRemindOffsetMin)} · " +
                        remindStateLabel(task.remindState)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = summary, color = TextMain, fontSize = 14.sp)
                    if (reminderActive) {
                        when {
                            !notificationsOn -> Text(
                                text = if (!notificationEnabled) {
                                    "通知已关闭：可在设置中重新开启"
                                } else {
                                    "通知已关闭：系统通知权限未授予，到期时不会提醒"
                                },
                                color = WarningOrange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )

                            task.remindState == Task.REMIND_MISSED -> Text(
                                text = "已错过提醒：到期前未能发出通知",
                                color = WarningOrange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )

                            task.remindState == Task.REMIND_NOT_REMINDED -> {
                                val trigger = ReminderTime.compute(
                                    dueAt = task.dueAt,
                                    taskOffsetMin = task.remindOffsetMin,
                                    defaultOffsetMin = defaultRemindOffsetMin,
                                    nowMillis = nowMillis,
                                )
                                if (trigger is ReminderTime.Result.Scheduled) {
                                    Text(
                                        text = "将于 ${formatShortDateTime(trigger.triggerAt)} 提醒",
                                        color = TextSub,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                        if (notificationsOn && !exactAlarmAvailable) {
                            Text(
                                text = "提醒可能延迟：系统未允许「闹钟和提醒」权限",
                                color = WarningOrange,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
            InfoRow(label = "创建时间") {
                Text(text = formatFullDateTime(task.createdAt), color = TextMain, fontSize = 14.sp)
            }
            InfoRow(label = "更新时间") {
                Text(text = formatFullDateTime(task.updatedAt), color = TextMain, fontSize = 14.sp)
            }
            InfoRow(label = "备注") {
                val note = task.note?.takeIf { it.isNotBlank() }
                Text(
                    text = note ?: "无备注",
                    color = if (note != null) TextMain else TextSub,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, content: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = TextSub,
            fontSize = 13.sp,
            modifier = Modifier.width(72.dp).padding(top = 1.dp),
        )
        Box(modifier = Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun HistorySection(history: List<TaskHistory>, categoryNames: Map<Long, String>) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "历史记录（${history.size}）",
                color = TextMain,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (history.isEmpty()) {
                Text(text = "暂无历史记录", color = TextSub, fontSize = 12.sp)
            } else {
                history.forEachIndexed { index, entry ->
                    val display = HistoryFormatter.describe(entry, categoryNames)
                    HistoryItem(
                        display = display,
                        changedAt = entry.changedAt,
                        isLast = index == history.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryItem(display: HistoryDisplay, changedAt: Long, isLast: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
    ) {
        Column(
            modifier = Modifier.width(34.dp).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val tint = historyTint(display.icon)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = historyIcon(display.icon),
                    contentDescription = display.title,
                    tint = tint,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(DividerColor)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = display.title,
                    color = TextMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatFullDateTime(changedAt),
                    color = TextSub,
                    fontSize = 11.sp,
                )
            }
            display.detail?.let { detail ->
                Text(
                    text = detail,
                    color = TextSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}

private fun historyIcon(icon: HistoryIcon): ImageVector = when (icon) {
    HistoryIcon.CREATE -> Icons.Filled.Add
    HistoryIcon.EDIT -> Icons.Filled.Edit
    HistoryIcon.START -> Icons.Filled.PlayArrow
    HistoryIcon.COMPLETE -> Icons.Filled.Check
    HistoryIcon.REOPEN -> Icons.Filled.Refresh
    HistoryIcon.REMIND -> Icons.Filled.Notifications
    HistoryIcon.SNOOZE -> Icons.Filled.KeyboardArrowDown
    HistoryIcon.DELETE -> Icons.Filled.Delete
    HistoryIcon.RESTORE -> Icons.Filled.KeyboardArrowUp
    HistoryIcon.REPEAT -> Icons.Filled.Refresh
    HistoryIcon.REPEAT_END -> Icons.Filled.Close
    HistoryIcon.OTHER -> Icons.Filled.Info
}

private fun historyTint(icon: HistoryIcon): Color = when (icon) {
    HistoryIcon.CREATE, HistoryIcon.START, HistoryIcon.RESTORE -> Indigo
    HistoryIcon.EDIT, HistoryIcon.SNOOZE -> Violet
    HistoryIcon.COMPLETE -> SuccessGreen
    HistoryIcon.REOPEN, HistoryIcon.REMIND -> WarningOrange
    HistoryIcon.DELETE -> ErrorRed
    HistoryIcon.REPEAT -> Indigo
    HistoryIcon.REPEAT_END -> WarningOrange
    HistoryIcon.OTHER -> TextSub
}

/** 毫秒时间戳 → 「MM-dd HH:mm」，用于提醒触发时刻提示。 */
private fun formatShortDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(shortDateFormatter)

private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun remindOffsetText(offsetMin: Int?, defaultOffsetMin: Int): String =
    if (offsetMin == null) {
        "跟随默认（${offsetLabel(defaultOffsetMin)}）"
    } else {
        offsetLabel(offsetMin)
    }

private fun offsetLabel(offsetMin: Int): String =
    if (offsetMin == 0) "到期时提醒" else "提前 $offsetMin 分钟"

private fun remindStateLabel(state: Int): String = when (state) {
    Task.REMIND_NOT_REMINDED -> "未提醒"
    Task.REMIND_DONE -> "已提醒"
    Task.REMIND_MISSED -> "已错过"
    else -> "未知"
}
