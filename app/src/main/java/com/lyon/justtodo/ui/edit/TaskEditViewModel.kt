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
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.ui.category.CategoryEditor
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
    val titleError: String? = null,
    val saveError: String? = null,
    val saving: Boolean = false,
    val showPastDueConfirm: Boolean = false,
    val finished: Boolean = false,
    /** 编辑页内「新建分类」弹窗状态；null 表示关闭。 */
    val categoryEditor: CategoryEditor? = null,
    val categorySaving: Boolean = false,
)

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
                val draft = TaskDraft(
                    id = current.taskId,
                    title = current.title.trim(),
                    note = current.note.ifBlank { null },
                    categoryId = current.categoryId ?: 0L,
                    dueAt = if (current.hasDueDate) current.dueAt else null,
                    remindOffsetMin = current.remindOffsetMin,
                    priority = current.priority,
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
)
