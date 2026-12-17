package com.lyon.justtodo.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyon.justtodo.domain.model.RepeatRule
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.ui.category.CategoryEditorDialog
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.PriorityStyle
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * 任务编辑页。
 *
 * 新建与编辑共用同一页面：`state.taskId == null` 时为新建，否则回填已有任务。
 * 六个可编辑字段对应需求文档 FR-1：标题、分类、到期时间、提醒提前量、优先级、备注。
 *
 * @param onBack 取消/返回时调用
 * @param onSaved 保存成功后调用（由外层关闭编辑页）
 * @param exactAlarmAvailable 是否已获得「闹钟和提醒」权限；false 时提示提醒可能延迟
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditScreen(
    viewModel: TaskEditViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    exactAlarmAvailable: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    // 新建时默认收起高级字段，页面只保留标题、分类、到期时间；
    // 编辑已有任务时自动展开，避免把用户填过的提醒、优先级、备注藏起来。
    var showMore by rememberSaveable { mutableStateOf(false) }

    // 有未保存修改时先确认，避免误触返回丢失输入。
    val requestBack: () -> Unit = {
        if (viewModel.isDirty()) showDiscardDialog = true else onBack()
    }

    BackHandler(onBack = requestBack)

    LaunchedEffect(state.finished) {
        if (state.finished) onSaved()
    }

    LaunchedEffect(state.loading, state.taskId) {
        if (!state.loading && state.taskId != null) showMore = true
    }

    if (state.loading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Bg),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = Indigo)
        }
        return
    }

    // BR-1.1：标题为空时保存按钮置灰，并在输入框下方持续给出提示。
    val canSave = state.title.trim().isNotEmpty() && !state.saving

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text(if (state.taskId == null) "新建任务" else "编辑任务") },
                navigationIcon = {
                    IconButton(onClick = requestBack) {
                        Icon(Icons.Filled.Close, contentDescription = "取消")
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = canSave) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // imePadding 必须在 verticalScroll 之前：
                // 先缩小滚动视口，聚焦输入框时系统才能把它滚到键盘上方。
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 标题（必填，最多 50 字）
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text("标题") },
                placeholder = { Text("想做什么？") },
                singleLine = true,
                isError = state.titleError != null,
                supportingText = {
                    Text(
                        text = state.titleError
                            ?: if (state.title.isBlank()) {
                                "请输入任务标题"
                            } else {
                                "${state.title.length}/50"
                            }
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            // 分类
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("分类")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = state.categoryId == category.id,
                            onClick = { viewModel.onCategorySelected(category.id) },
                            label = { Text(category.name) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(category.color))
                                )
                            },
                        )
                    }
                    // FR-2：编辑页分类选择器提供「新建分类」入口，创建后自动选中
                    FilterChip(
                        selected = false,
                        onClick = viewModel::openCategoryEditor,
                        label = { Text("＋ 新建分类") },
                    )
                }
            }

            // 到期时间：开关 + 日期/时间两个选择器
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "到期时间",
                        color = TextMain,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.hasDueDate,
                        onCheckedChange = viewModel::onHasDueDateChange,
                    )
                }
                if (state.hasDueDate) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(state.dueAt?.let(::formatDate) ?: "选择日期")
                        }
                        OutlinedButton(
                            onClick = { showTimePicker = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(state.dueAt?.let(::formatTime) ?: "选择时间")
                        }
                    }
                }
            }

            // 重复（EF-1）：没有到期时间就无法推算下一次，开关关闭时不展示
            if (state.hasDueDate) {
                RepeatSection(
                    state = state,
                    onFrequencyChange = viewModel::onRepeatFrequencyChange,
                    onIntervalChange = viewModel::onRepeatIntervalChange,
                    onWeekdayToggle = viewModel::onRepeatWeekdayToggle,
                    onMonthDayChange = viewModel::onRepeatMonthDayChange,
                    onEndRepeat = viewModel::endRepeat,
                )
            }

            // 高级字段默认收起：新建时页面更短，编辑已有任务时自动展开
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardBg)
                    .clickable { showMore = !showMore }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "更多选项",
                    color = TextMain,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (showMore) "收起" else "提醒、优先级、备注",
                    color = TextSub,
                    fontSize = 13.sp,
                )
                Icon(
                    imageVector = if (showMore) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = null,
                    tint = TextSub,
                )
            }

            if (showMore) {
                // 提醒提前量：null 表示跟随设置里的默认值
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("提醒提前量")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.remindOffsetMin == null,
                            onClick = { viewModel.onRemindOffsetChange(null) },
                            label = {
                                val default = state.defaultRemindOffsetMin
                                Text(
                                    if (default == 0) "默认（到期时）"
                                    else "默认（提前 $default 分钟）"
                                )
                            },
                        )
                        listOf(0, 5, 10, 30).forEach { minutes ->
                            FilterChip(
                                selected = state.remindOffsetMin == minutes,
                                onClick = { viewModel.onRemindOffsetChange(minutes) },
                                label = { Text("$minutes 分钟") },
                            )
                        }
                    }
                    if (!exactAlarmAvailable) {
                        Text(
                            text = "系统未允许「闹钟和提醒」权限，提醒可能延迟几分钟",
                            color = Color(0xFFD97706),
                            fontSize = 12.sp,
                        )
                    }
                }

                // 优先级：颜色 + 文字，避免只靠颜色传达信息
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("优先级")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PriorityOption(
                            label = PriorityStyle.labelOf(Task.PRIORITY_LOW),
                            color = PriorityStyle.colorOf(Task.PRIORITY_LOW),
                            selected = state.priority == Task.PRIORITY_LOW,
                            onClick = { viewModel.onPriorityChange(Task.PRIORITY_LOW) },
                        )
                        PriorityOption(
                            label = PriorityStyle.labelOf(Task.PRIORITY_MEDIUM),
                            color = PriorityStyle.colorOf(Task.PRIORITY_MEDIUM),
                            selected = state.priority == Task.PRIORITY_MEDIUM,
                            onClick = { viewModel.onPriorityChange(Task.PRIORITY_MEDIUM) },
                        )
                        PriorityOption(
                            label = PriorityStyle.labelOf(Task.PRIORITY_HIGH),
                            color = PriorityStyle.colorOf(Task.PRIORITY_HIGH),
                            selected = state.priority == Task.PRIORITY_HIGH,
                            onClick = { viewModel.onPriorityChange(Task.PRIORITY_HIGH) },
                        )
                    }
                }

                // 备注
                OutlinedTextField(
                    value = state.note,
                    onValueChange = viewModel::onNoteChange,
                    label = { Text("备注（可选）") },
                    supportingText = { Text("${state.note.length}/500") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state.saveError?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 14.sp,
                )
            }

            // 底部保存按钮，方便单手操作
            Button(
                onClick = viewModel::save,
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("保存")
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    // 新建分类弹窗（复用分类管理页的编辑弹窗）
    state.categoryEditor?.let { editor ->
        CategoryEditorDialog(
            editor = editor,
            saving = state.categorySaving,
            onNameChange = viewModel::onCategoryEditorNameChange,
            onColorChange = viewModel::onCategoryEditorColorChange,
            onDismiss = viewModel::dismissCategoryEditor,
            onConfirm = viewModel::confirmCategoryEditor,
        )
    }

    // 日期选择器
    if (showDatePicker) {
        val initialDate = state.dueAt?.let(::millisToLocalDate) ?: LocalDate.now()
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = datePickerMillis(initialDate),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = datePickerState.selectedDateMillis
                        if (selected != null) {
                            val date = dateFromPickerMillis(selected)
                            val time = state.dueAt?.let(::millisToLocalTime) ?: LocalTime.of(20, 0)
                            viewModel.onDueAtChange(
                                combineDateAndTime(date, time.hour, time.minute)
                            )
                        }
                        showDatePicker = false
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // 时间选择器：用 TimeInput 而不是表盘，窄屏也能完整显示
    if (showTimePicker) {
        val initialTime = state.dueAt?.let(::millisToLocalTime) ?: LocalTime.of(20, 0)
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true,
        )
        Dialog(onDismissRequest = { showTimePicker = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = CardBg) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "选择时间",
                        color = TextMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(16.dp))
                    TimeInput(state = timePickerState)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showTimePicker = false }) { Text("取消") }
                        TextButton(
                            onClick = {
                                val date = state.dueAt?.let(::millisToLocalDate) ?: LocalDate.now()
                                viewModel.onDueAtChange(
                                    combineDateAndTime(
                                        date,
                                        timePickerState.hour,
                                        timePickerState.minute,
                                    )
                                )
                                showTimePicker = false
                            },
                        ) { Text("确定") }
                    }
                }
            }
        }
    }

    // 到期时间早于当前时间的二次确认
    if (state.showPastDueConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPastDueConfirm,
            title = { Text("到期时间已过") },
            text = {
                Text("该到期时间早于当前时间，保存后任务会立即显示为已逾期，且不会补发提醒。确定保存吗？")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmPastDue) { Text("仍然保存") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPastDueConfirm) { Text("返回修改") }
            },
        )
    }

    // 放弃修改确认
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("放弃修改？") },
            text = { Text("当前修改尚未保存，返回后将丢失。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                ) { Text("放弃") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("继续编辑") }
            },
        )
    }
}

/** 表单分组标题。 */
@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = TextSub,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/**
 * 重复设置（EF-1）。
 *
 * 频率用横向 FilterChip 选择；选中「每天」后可调「每 N 天」，
 * 「每周」用星期多选，「每月」用日期步进器（1～31，短月份在生成时顺延）。
 */
@Composable
private fun RepeatSection(
    state: TaskEditUiState,
    onFrequencyChange: (RepeatFrequencyOption) -> Unit,
    onIntervalChange: (Int) -> Unit,
    onWeekdayToggle: (DayOfWeek) -> Unit,
    onMonthDayChange: (Int) -> Unit,
    onEndRepeat: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("重复")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RepeatFrequencyOption.entries.forEach { option ->
                FilterChip(
                    selected = state.repeatFrequency == option,
                    onClick = { onFrequencyChange(option) },
                    label = { Text(option.label) },
                )
            }
        }

        when (state.repeatFrequency) {
            RepeatFrequencyOption.NO_REPEAT -> Unit

            RepeatFrequencyOption.DAILY -> {
                StepperRow(
                    label = "频率",
                    valueText = if (state.repeatInterval == 1) {
                        "每天"
                    } else {
                        "每 ${state.repeatInterval} 天"
                    },
                    canDecrease = state.repeatInterval > 1,
                    canIncrease = state.repeatInterval < RepeatRule.MAX_INTERVAL,
                    onDecrease = { onIntervalChange(state.repeatInterval - 1) },
                    onIncrease = { onIntervalChange(state.repeatInterval + 1) },
                )
                Text(
                    text = "按当前到期时间往后推算，时刻保持不变",
                    color = TextSub,
                    fontSize = 12.sp,
                )
            }

            RepeatFrequencyOption.WEEKLY -> {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RepeatRule.ALL_WEEKDAYS.forEach { day ->
                        FilterChip(
                            selected = day in state.repeatWeekdays,
                            onClick = { onWeekdayToggle(day) },
                            label = { Text("周${RepeatRule.weekdayLabel(day)}") },
                        )
                    }
                }
                if (state.repeatWeekdays.isEmpty()) {
                    Text(text = "请至少选择一天", color = TextSub, fontSize = 12.sp)
                }
            }

            RepeatFrequencyOption.MONTHLY -> {
                StepperRow(
                    label = "日期",
                    valueText = "每月 ${state.repeatMonthDay} 日",
                    canDecrease = state.repeatMonthDay > 1,
                    canIncrease = state.repeatMonthDay < 31,
                    onDecrease = { onMonthDayChange(state.repeatMonthDay - 1) },
                    onIncrease = { onMonthDayChange(state.repeatMonthDay + 1) },
                )
                Text(
                    text = "遇到没有这一天的月份，顺延到当月最后一天",
                    color = TextSub,
                    fontSize = 12.sp,
                )
            }
        }

        // 已有规则时提供「结束重复」：立即停止后续自动生成，现有实例保留
        if (state.repeatEnabledInStore) {
            TextButton(
                onClick = onEndRepeat,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
            ) {
                Text(text = "结束重复", color = MaterialTheme.colorScheme.error)
            }
            Text(
                text = "结束后不再自动生成下一次，已有任务保留",
                color = TextSub,
                fontSize = 12.sp,
            )
        }
    }
}

/** 带 −/＋ 的数值步进行，用于「每 N 天」和「每月 N 日」。 */
@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            color = TextSub,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onDecrease,
            enabled = canDecrease,
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) { Text("−") }
        Text(text = valueText, color = TextMain, fontSize = 14.sp)
        TextButton(
            onClick = onIncrease,
            enabled = canIncrease,
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) { Text("＋") }
    }
}

/** 重复频率选项的中文标签。 */
private val RepeatFrequencyOption.label: String
    get() = when (this) {
        RepeatFrequencyOption.NO_REPEAT -> "不重复"
        RepeatFrequencyOption.DAILY -> "每天"
        RepeatFrequencyOption.WEEKLY -> "每周"
        RepeatFrequencyOption.MONTHLY -> "每月"
    }

/** 优先级选项：颜色圆点 + 文字，满足「颜色不作为唯一信息载体」的要求。 */
@Composable
private fun PriorityOption(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        },
    )
}
