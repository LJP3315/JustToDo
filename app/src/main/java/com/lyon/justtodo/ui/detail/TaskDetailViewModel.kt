package com.lyon.justtodo.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskHistory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 任务详情页状态（T40 / T41 / T42）。
 *
 * @property loading 首次数据加载中
 * @property task 任务实体；加载完成后为 null 表示任务不存在或已删除
 * @property nextOccurrenceAt 同一系列下一个未完成实例的到期时间（EF-1）；null 表示没有后续实例
 * @property deleted 本次会话内刚执行过删除，界面据此返回上一页
 */
data class TaskDetailUiState(
    val loading: Boolean = true,
    val task: Task? = null,
    val categories: List<Category> = emptyList(),
    val history: List<TaskHistory> = emptyList(),
    val defaultRemindOffsetMin: Int = 10,
    val notificationEnabled: Boolean = true,
    val nextOccurrenceAt: Long? = null,
    val deleted: Boolean = false,
) {
    /** 分类 id → 分类名，用于详情展示与编辑历史差异翻译。 */
    val categoryNames: Map<Long, String>
        get() = categories.associate { it.id to it.name }
}

class TaskDetailViewModel(
    private val repository: AppRepository,
    private val taskId: Long,
) : ViewModel() {

    private val deleted = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /**
     * 当前任务。界面状态与「下一次实例」共用这一条订阅：
     * Room 的 Flow 每收集一次就开一条查询，重复收集会让测试与页面都多一倍负载。
     */
    private val taskFlow: Flow<Task?> = repository.observeTask(taskId)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val uiState: StateFlow<TaskDetailUiState> = combine(
        taskFlow,
        repository.observeAllCategories(),
        repository.observeHistory(taskId),
        repository.observeSettings(),
        deleted,
    ) { task, categories, history, settings, isDeleted ->
        TaskDetailUiState(
            loading = false,
            task = task,
            categories = categories,
            history = history,
            defaultRemindOffsetMin = settings.defaultRemindOffsetMin,
            notificationEnabled = settings.notificationEnabled,
            deleted = isDeleted,
        )
    }.combine(nextOccurrenceFlow()) { state, nextAt ->
        state.copy(nextOccurrenceAt = nextAt)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskDetailUiState())

    /**
     * 同一系列中比当前任务更晚、且未完成的下一次实例（EF-1）。
     *
     * 序列 id 由当前任务决定（实例取 repeat_parent_id，模板取自身 id）；
     * 没有规则时直接发射 null，不订阅额外查询。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun nextOccurrenceFlow(): Flow<Long?> =
        taskFlow.flatMapLatest { task ->
            val seriesId = task?.let { it.repeatParentId ?: it.id }
            if (task?.repeatRule == null || seriesId == null) {
                flowOf(null)
            } else {
                repository.observePendingInstances(seriesId).map { instances ->
                    instances
                        .filter { instance ->
                            instance.id != task.id &&
                                (instance.dueAt ?: Long.MIN_VALUE) > (task.dueAt ?: Long.MIN_VALUE)
                        }
                        .minByOrNull { it.dueAt ?: Long.MAX_VALUE }
                        ?.dueAt
                }
            }
        }

    /** 按状态机切换状态（T41）；非法切换被拒绝并提示。 */
    fun setStatus(targetStatus: Int) {
        viewModelScope.launch {
            val changed = repository.setStatus(taskId, targetStatus)
            if (!changed) {
                _message.value = "无法切换到该状态"
            }
        }
    }

    /** 删除任务（仅本次，T40 / BR-5.5）；成功后通知界面返回。 */
    fun delete() {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            deleted.value = true
        }
    }

    /** 删除本次及未来实例（BR-5.5）；已完成的实例保留。 */
    fun deleteWithFuture() {
        viewModelScope.launch {
            repository.deleteTaskWithFutureInstances(taskId)
            deleted.value = true
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        fun factory(repository: AppRepository, taskId: Long): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { TaskDetailViewModel(repository, taskId) }
            }
    }
}
