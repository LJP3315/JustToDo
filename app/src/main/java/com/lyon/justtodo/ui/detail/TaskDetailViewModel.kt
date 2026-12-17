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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 任务详情页状态（T40 / T41 / T42）。
 *
 * @property loading 首次数据加载中
 * @property task 任务实体；加载完成后为 null 表示任务不存在或已删除
 * @property deleted 本次会话内刚执行过删除，界面据此返回上一页
 */
data class TaskDetailUiState(
    val loading: Boolean = true,
    val task: Task? = null,
    val categories: List<Category> = emptyList(),
    val history: List<TaskHistory> = emptyList(),
    val defaultRemindOffsetMin: Int = 0,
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

    private val defaultOffset = MutableStateFlow(0)
    private val deleted = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<TaskDetailUiState> = combine(
        repository.observeTask(taskId),
        repository.observeAllCategories(),
        repository.observeHistory(taskId),
        defaultOffset,
        deleted,
    ) { task, categories, history, offset, isDeleted ->
        TaskDetailUiState(
            loading = false,
            task = task,
            categories = categories,
            history = history,
            defaultRemindOffsetMin = offset,
            deleted = isDeleted,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskDetailUiState())

    init {
        viewModelScope.launch {
            defaultOffset.value = repository.getDefaultRemindOffsetMin()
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

    /** 删除任务（T40）；成功后通知界面返回。 */
    fun delete() {
        viewModelScope.launch {
            repository.deleteTask(taskId)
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
