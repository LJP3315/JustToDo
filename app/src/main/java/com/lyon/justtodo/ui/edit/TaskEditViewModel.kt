package com.lyon.justtodo.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.CategoryResult
import com.lyon.justtodo.domain.model.CategoryRules
import com.lyon.justtodo.domain.model.RepeatRule
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.ui.category.CategoryEditor
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 任务编辑页的界面状态。
 *
 * 表单字段用基础类型保存，保存时再组装成 [TaskDraft]，
 * 这样界面层不需要接触 Room 实体。
 */
data class TaskEditUiState(
    val loading: Boolean = true,
    val taskId: Long? = null,
    val title: String = "",
    val note: String = "",
    val categories: List<Category> = emptyList(),
    val categoryId: Long? = null,
    val hasDueDate: Boolean = true,
    val dueAt: Long? = null,
    val remindOffsetMin: Int? = null,
    val defaultRemindOffsetMin: Int = 10,
    val priority: Int = Task.PRIORITY_MEDIUM,
    /** 重复频率选项（EF-1）；NO_REPEAT 表示不重复。 */
    val repeatFrequency: RepeatFrequencyOption = RepeatFrequencyOption.NO_REPEAT,
    /** 「每 N 天」的间隔，仅当频率为 DAILY 时生效。 */
    val repeatInterval: Int = 1,
    /** 每周重复时选中的星期；空集合表示还没选。 */
    val repeatWeekdays: Set<DayOfWeek> = emptySet(),
    /** 每月重复时的日期（1～31）。 */
    val repeatMonthDay: Int = 1,
    /** 编辑模式下数据库里已保存重复规则；用于显示「结束重复」入口。 */
    val repeatEnabledInStore: Boolean = false,
    val titleError: String? = null,
    val saveError: String? = null,
    val saving: Boolean = false,
    val showPastDueConfirm: Boolean = false,
    val finished: Boolean = false,
    /** 编辑页内「新建分类」弹窗状态；null 表示关闭。 */
    val categoryEditor: CategoryEditor? = null,
    val categorySaving: Boolean = false,
) {
    /**
     * 当前规则能否保存：每周至少选一天，每月日期合法。
     * 不可能通过界面构造非法值，这里只是保存前的兜底。
     */
    val repeatRuleValid: Boolean
        get() = when (repeatFrequency) {
            RepeatFrequencyOption.WEEKLY -> repeatWeekdays.isNotEmpty()
            RepeatFrequencyOption.MONTHLY -> repeatMonthDay in 1..31
            RepeatFrequencyOption.NO_REPEAT, RepeatFrequencyOption.DAILY -> true
        }

    /** 组装后的规则；不重复或规则不完整时返回 null。 */
    val effectiveRepeatRule: RepeatRule?
        get() = when (repeatFrequency) {
            RepeatFrequencyOption.NO_REPEAT -> null
            RepeatFrequencyOption.DAILY -> RepeatRule(
                frequency = RepeatRule.Frequency.DAILY,
                interval = repeatInterval.coerceIn(1, RepeatRule.MAX_INTERVAL),
            )

            RepeatFrequencyOption.WEEKLY -> if (repeatWeekdays.isEmpty()) {
                null
            } else {
                RepeatRule(
                    frequency = RepeatRule.Frequency.WEEKLY,
                    weekdays = repeatWeekdays,
                )
            }

            RepeatFrequencyOption.MONTHLY -> RepeatRule(
                frequency = RepeatRule.Frequency.MONTHLY,
                monthDay = repeatMonthDay.coerceIn(1, 31),
            )
        }
}

/** 重复频率的界面选项；NO_REPEAT 表示不重复。 */
enum class RepeatFrequencyOption { NO_REPEAT, DAILY, WEEKLY, MONTHLY }

/**
 * 任务编辑页 ViewModel。
 *
 * 负责三件事：
 * 1. 新建时给出默认值（默认分类、最近 20:00、中优先级）；
 * 2. 编辑时按 id 读取任务并回填；
 * 3. 校验后通过 Repository 保存，保存成功用 [TaskEditUiState.finished] 通知界面返回。
 *
 * @param taskId 为 null 表示新建任务，否则为要编辑的任务 id
 */
class TaskEditViewModel(
    private val repository: AppRepository,
    private val taskId: Long?,
) : ViewModel() {

    private val _state = MutableStateFlow(TaskEditUiState())
    val state: StateFlow<TaskEditUiState> = _state.asStateFlow()

    /** 表单初始快照，用于判断「是否有未保存修改」。 */
    private var initialSnapshot: TaskFormSnapshot? = null

    init {
        load()
    }

    /** 读取分类、默认提前量，以及编辑模式下的任务数据。 */
    private fun load() {
        viewModelScope.launch {
            try {
                val categories = repository.getCategories()
                val defaultOffset = repository.getDefaultRemindOffsetMin()
                val task = taskId?.let { repository.getTask(it) }
                val now = System.currentTimeMillis()

                if (taskId != null && task == null) {
                    // 保留 taskId，避免界面误以为这是「新建」而覆盖出一条新任务。
                    _state.update {
                        it.copy(
                            loading = false,
                            taskId = taskId,
                            saveError = "任务不存在或已被删除",
                        )
                    }
                    return@launch
                }

                val loaded = if (task != null) {
                    val rule = RepeatRule.parse(task.repeatRule)
                    TaskEditUiState(
                        loading = false,
                        taskId = task.id,
                        title = task.title,
                        note = task.note.orEmpty(),
                        categories = categories,
                        categoryId = task.categoryId,
                        hasDueDate = task.dueAt != null,
                        dueAt = task.dueAt ?: defaultDueAt(now),
                        remindOffsetMin = task.remindOffsetMin,
                        defaultRemindOffsetMin = defaultOffset,
                        priority = task.priority,
                        repeatFrequency = rule.toFrequencyOption(),
                        repeatInterval = rule?.interval ?: 1,
                        repeatWeekdays = rule?.weekdays.orEmpty(),
                        repeatMonthDay = rule?.monthDay
                            ?: task.dueAt.toMonthDay(now),
                        repeatEnabledInStore = rule != null,
                    )
                } else {
                    TaskEditUiState(
                        loading = false,
                        taskId = null,
                        categories = categories,
                        categoryId = categories.firstOrNull()?.id,
                        hasDueDate = true,
                        dueAt = defaultDueAt(now),
                        remindOffsetMin = null,
                        defaultRemindOffsetMin = defaultOffset,
                        priority = Task.PRIORITY_MEDIUM,
                        repeatMonthDay = defaultDueAt(now).toMonthDay(now),
                    )
                }
                initialSnapshot = loaded.toSnapshot()
                _state.value = loaded
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        saveError = "加载失败：${e.message ?: "未知错误"}",
                    )
                }
            }
        }
    }

    /** 标题输入：最多 50 字，输入时清除上一次的错误提示。 */
    fun onTitleChange(value: String) {
        _state.update { it.copy(title = value.take(MAX_TITLE_LENGTH), titleError = null) }
    }

    /** 备注输入：最多 500 字。 */
    fun onNoteChange(value: String) {
        _state.update { it.copy(note = value.take(MAX_NOTE_LENGTH)) }
    }

    /** 选择分类。 */
    fun onCategorySelected(categoryId: Long) {
        _state.update { it.copy(categoryId = categoryId) }
    }

    /** 打开编辑页内的「新建分类」弹窗（FR-2 分类选择器的快捷入口）。 */
    fun openCategoryEditor() {
        _state.update {
            it.copy(
                categoryEditor = CategoryEditor(color = CategoryRules.COLOR_PRESETS.first()),
            )
        }
    }

    fun dismissCategoryEditor() {
        if (_state.value.categorySaving) return
        _state.update { it.copy(categoryEditor = null) }
    }

    fun onCategoryEditorNameChange(value: String) {
        _state.update { state ->
            state.categoryEditor?.let { editor ->
                state.copy(
                    categoryEditor = editor.copy(
                        name = value.take(CategoryRules.MAX_NAME_LENGTH),
                        nameError = null,
                    )
                )
            } ?: state
        }
    }

    fun onCategoryEditorColorChange(color: Int) {
        _state.update { state ->
            state.categoryEditor?.let { editor ->
                state.copy(categoryEditor = editor.copy(color = color))
            } ?: state
        }
    }

    /**
     * 创建新分类并自动选中；校验失败（如重名）时把错误留在弹窗里。
     * 分类创建成功不会改变表单其他字段，也不会触发保存任务。
     */
    fun confirmCategoryEditor() {
        val editor = _state.value.categoryEditor ?: return
        if (_state.value.categorySaving) return
        viewModelScope.launch {
            _state.update { it.copy(categorySaving = true) }
            when (val result = repository.addCategory(editor.name, editor.color)) {
                CategoryResult.Success -> {
                    val trimmed = editor.name.trim()
                    val categories = repository.getCategories()
                    val created = categories.firstOrNull { it.name == trimmed }
                    _state.update { state ->
                        state.copy(
                            categorySaving = false,
                            categoryEditor = null,
                            categories = categories,
                            categoryId = created?.id ?: state.categoryId,
                        )
                    }
                }

                is CategoryResult.Error -> _state.update { state ->
                    state.copy(
                        categorySaving = false,
                        categoryEditor = state.categoryEditor?.copy(nameError = result.message),
                    )
                }
            }
        }
    }

    /** 打开／关闭「设置到期时间」开关。 */
    fun onHasDueDateChange(enabled: Boolean) {
        _state.update { state ->
            state.copy(
                hasDueDate = enabled,
                dueAt = if (enabled && state.dueAt == null) {
                    defaultDueAt(System.currentTimeMillis())
                } else {
                    state.dueAt
                },
            )
        }
    }

    /** 日期或时间选择器确认后写入新的到期时间。 */
    fun onDueAtChange(millis: Long) {
        _state.update { it.copy(hasDueDate = true, dueAt = millis) }
    }

    /** 选择提醒提前量；null 表示跟随设置里的默认值。 */
    fun onRemindOffsetChange(minutes: Int?) {
        _state.update { it.copy(remindOffsetMin = minutes) }
    }

    /** 选择优先级。 */
    fun onPriorityChange(priority: Int) {
        _state.update { it.copy(priority = priority) }
    }

    /**
     * 选择重复频率（EF-1）。
     *
     * 首次切到「每周」时默认勾上到期时间所在的那一天，减少一次点击；
     * 切到「每月」时默认取到期日，避免落到 1 号。
     */
    fun onRepeatFrequencyChange(option: RepeatFrequencyOption) {
        _state.update { state ->
            val dueDate = state.dueAt?.toLocalDate()
            state.copy(
                repeatFrequency = option,
                repeatWeekdays = if (option == RepeatFrequencyOption.WEEKLY &&
                    state.repeatWeekdays.isEmpty() && dueDate != null
                ) {
                    setOf(dueDate.dayOfWeek)
                } else {
                    state.repeatWeekdays
                },
                repeatMonthDay = if (option == RepeatFrequencyOption.MONTHLY && dueDate != null) {
                    dueDate.dayOfMonth
                } else {
                    state.repeatMonthDay
                },
            )
        }
    }

    /** 选择「每 N 天」的间隔；N 限制在 1～[RepeatRule.MAX_INTERVAL]。 */
    fun onRepeatIntervalChange(interval: Int) {
        _state.update {
            it.copy(repeatInterval = interval.coerceIn(1, RepeatRule.MAX_INTERVAL))
        }
    }

    /**
     * 勾选／取消某个星期（每周重复）。
     * 取消最后一天说明用户不想重复，退回「不重复」而不是留下不完整的规则。
     */
    fun onRepeatWeekdayToggle(day: DayOfWeek) {
        _state.update { state ->
            val days = state.repeatWeekdays.toMutableSet()
            if (!days.add(day)) days.remove(day)
            state.copy(
                repeatWeekdays = days,
                repeatFrequency = if (days.isEmpty()) {
                    RepeatFrequencyOption.NO_REPEAT
                } else {
                    RepeatFrequencyOption.WEEKLY
                },
            )
        }
    }

    /** 选择每月重复的日期（1～31；短月份在生成时顺延，BR-5.2）。 */
    fun onRepeatMonthDayChange(day: Int) {
        _state.update { it.copy(repeatMonthDay = day.coerceIn(1, 31)) }
    }

    /**
     * 结束整个系列的重复（EF-1，BR-5.5 的配套操作）。
     *
     * 立即清除数据库里的规则（现有实例保留），并把表单的重复选项重置为「不重复」；
     * 同时更新初始快照，避免这次成功操作被当成未保存修改。
     */
    fun endRepeat() {
        val id = _state.value.taskId ?: return
        viewModelScope.launch {
            if (repository.endRepeat(id)) {
                _state.update {
                    it.copy(
                        repeatFrequency = RepeatFrequencyOption.NO_REPEAT,
                        repeatWeekdays = emptySet(),
                        repeatEnabledInStore = false,
                    )
                }
                initialSnapshot = initialSnapshot?.copy(repeatRule = null)
            } else {
                _state.update { it.copy(saveError = "结束重复失败，请重试") }
            }
        }
    }

    /** 用户取消「到期时间已过」确认弹窗。 */
    fun dismissPastDueConfirm() {
        _state.update { it.copy(showPastDueConfirm = false) }
    }

    /**
     * 保存入口。
     *
     * 到期时间早于当前时间时先弹二次确认（BR-1.2 / BR-1.3），
     * 确认后再真正写库，避免误建已过期任务。
     */
    fun save() {
        val current = _state.value
        if (current.loading || current.saving) return
        if (!validate(current)) return

        val dueAt = if (current.hasDueDate) current.dueAt else null
        // 只有「本次把到期时间改到过去」才需要二次确认；
        // 编辑一条本来就已逾期的任务（例如只改备注）不应反复弹窗。
        if (dueAt != null &&
            dueAt < System.currentTimeMillis() &&
            isDueAtChanged(dueAt)
        ) {
            _state.update { it.copy(showPastDueConfirm = true) }
            return
        }
        performSave()
    }

    /** 用户在「到期时间已过」弹窗中点「仍然保存」。 */
    fun confirmPastDue() {
        _state.update { it.copy(showPastDueConfirm = false) }
        performSave()
    }

    /** 是否有未保存的表单修改，用于返回时的二次确认。 */
    fun isDirty(): Boolean {
        val snapshot = initialSnapshot ?: return false
        return snapshot != _state.value.toSnapshot()
    }

    /**
     * 到期时间是否与初始值不同。
     *
     * 用于区分「本次补录了一个过去时间」和「编辑一条本来就已逾期的任务」：
     * 前者需要二次确认，后者不应反复打断用户。
     */
    private fun isDueAtChanged(dueAt: Long): Boolean {
        val initial = initialSnapshot ?: return true
        val originalDueAt = if (initial.hasDueDate) initial.dueAt else null
        return dueAt != originalDueAt
    }

    private fun validate(state: TaskEditUiState): Boolean {
        if (state.title.trim().isEmpty()) {
            _state.update { it.copy(titleError = "请输入任务标题") }
            return false
        }
        if (state.note.length > MAX_NOTE_LENGTH) {
            _state.update { it.copy(saveError = "备注不能超过 $MAX_NOTE_LENGTH 字") }
            return false
        }
        return true
    }

    /** 组装草稿并写库；失败时保留表单内容，只提示错误。 */
    private fun performSave() {
        viewModelScope.launch {
            _state.update { it.copy(saving = true, saveError = null) }
            try {
                val current = _state.value
                val dueAt = if (current.hasDueDate) current.dueAt else null
                val draft = TaskDraft(
                    id = current.taskId,
                    title = current.title.trim(),
                    note = current.note.ifBlank { null },
                    categoryId = current.categoryId ?: 0L,
                    dueAt = dueAt,
                    remindOffsetMin = current.remindOffsetMin,
                    priority = current.priority,
                    // 没有到期时间就无法推算后续实例，规则不保存。
                    repeatRule = dueAt?.let { current.effectiveRepeatRule?.serialize() },
                )
                val success = if (current.taskId == null) {
                    repository.addTask(draft) != null
                } else {
                    repository.updateTask(draft)
                }
                if (success) {
                    _state.update { it.copy(saving = false, finished = true) }
                } else {
                    _state.update {
                        it.copy(saving = false, saveError = "保存失败，请检查输入后重试")
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        saving = false,
                        saveError = "保存失败：${e.message ?: "未知错误"}",
                    )
                }
            }
        }
    }

    companion object {
        private const val MAX_TITLE_LENGTH = 50
        private const val MAX_NOTE_LENGTH = 500

        /** 手动依赖注入的工厂：把 Repository 与任务 id 传给 ViewModel。 */
        fun factory(
            repository: AppRepository,
            taskId: Long?,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { TaskEditViewModel(repository, taskId) }
        }
    }
}

/** 判断表单是否有修改时使用的快照，只包含用户可编辑字段。 */
private data class TaskFormSnapshot(
    val title: String,
    val note: String,
    val categoryId: Long?,
    val hasDueDate: Boolean,
    val dueAt: Long?,
    val remindOffsetMin: Int?,
    val priority: Int,
    val repeatRule: String?,
)

/** 把当前界面状态转成快照。 */
private fun TaskEditUiState.toSnapshot(): TaskFormSnapshot = TaskFormSnapshot(
    title = title,
    note = note,
    categoryId = categoryId,
    hasDueDate = hasDueDate,
    dueAt = dueAt,
    remindOffsetMin = remindOffsetMin,
    priority = priority,
    repeatRule = if (hasDueDate) effectiveRepeatRule?.serialize() else null,
)

/** 规则 → 界面频率选项。 */
private fun RepeatRule?.toFrequencyOption(): RepeatFrequencyOption = when (this?.frequency) {
    RepeatRule.Frequency.DAILY -> RepeatFrequencyOption.DAILY
    RepeatRule.Frequency.WEEKLY -> RepeatFrequencyOption.WEEKLY
    RepeatRule.Frequency.MONTHLY -> RepeatFrequencyOption.MONTHLY
    null -> RepeatFrequencyOption.NO_REPEAT
}

/** 毫秒时间戳 → 当月的日（1～31）；null 时取今天。 */
private fun Long?.toMonthDay(now: Long): Int =
    (this ?: now).toLocalDate().dayOfMonth

/** 毫秒时间戳 → 本地日期。 */
private fun Long.toLocalDate(): java.time.LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
