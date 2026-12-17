package com.lyon.justtodo.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.CategoryCount
import com.lyon.justtodo.domain.model.Task
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 首页 ViewModel：把数据库 Flow 转成 UI 状态，并承接用户的增删改操作。
 *
 * 页面旋转、进程内重建时数据不会丢；数据库变化会自动推送到界面。
 */
class HomeViewModel(private val repository: AppRepository) : ViewModel() {

    /** 首页任务列表，来自 Room 的 Flow，数据库一变界面就刷新。 */
    val tasks: StateFlow<List<Task>> = repository.observeTasks()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /**
     * 全部分类（含隐藏），供列表项显示分类名称与颜色。
     * 隐藏分类只从筛选条消失，任务卡片上的分类标签仍需正常显示（BR-2.5）。
     */
    val categories: StateFlow<List<Category>> = repository.observeAllCategories()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** 筛选条可见分类及未完成数角标（BR-2.4）。 */
    val categoriesWithCount: StateFlow<List<CategoryCount>> =
        repository.observeCategoriesWithCount()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /** 新增任务（标题由界面校验非空）。 */
    fun addTask(title: String) {
        viewModelScope.launch { repository.addTask(title) }
    }

    /** 勾选／取消勾选任务。 */
    fun toggleTask(id: Long) {
        viewModelScope.launch { repository.toggleTask(id) }
    }

    /**
     * 按状态机把任务切换到指定状态（T41 / BR-4.1）：
     * 勾选完成、重开为进行中、长按菜单切换状态都走这里。
     */
    fun setStatus(id: Long, status: Int) {
        viewModelScope.launch { repository.setStatus(id, status) }
    }

    /** 删除任务（软删除，界面移除后仍可在 5 秒内撤销）。 */
    fun deleteTask(id: Long) {
        viewModelScope.launch { repository.deleteTask(id) }
    }

    /** 提醒弹窗/通知上的「完成」：直接完成，不会把已完成任务重开。 */
    fun completeTask(id: Long) {
        viewModelScope.launch { repository.completeTask(id) }
    }

    /** 提醒弹窗/通知上的「稍后 10 分钟」。 */
    fun snoozeTask(id: Long) {
        viewModelScope.launch { repository.snoozeTask(id) }
    }

    /** 撤销删除：把软删除的任务恢复为可见，任务回到原来的排序位置。 */
    fun restoreTask(id: Long) {
        viewModelScope.launch { repository.restoreTask(id) }
    }

    companion object {
        /** 手动依赖注入的工厂：把 Repository 传给 ViewModel。 */
        fun factory(repository: AppRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { HomeViewModel(repository) }
        }
    }
}
