package com.lyon.justtodo.ui.permission

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.domain.notification.ExactAlarmPermissionPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 「闹钟和提醒」权限相关界面状态。
 *
 * @property exactAlarmGranted 当前是否允许使用精确闹钟
 * @property showFirstLaunchPrompt 是否显示首次进入时的说明弹层
 * @property isLoaded 是否已完成首次状态读取；测试与界面可据此避免读到默认值
 */
data class ExactAlarmPermissionUiState(
    val exactAlarmGranted: Boolean = true,
    val showFirstLaunchPrompt: Boolean = false,
    val isLoaded: Boolean = false,
)

/**
 * 精确闹钟权限的协调器。
 *
 * 这个权限没有系统授权框，只能引导用户跳到系统设置：
 * 1. 首次进入且从未引导过时，展示说明弹层；
 * 2. 引导记录先落盘再弹层，保证每次安装最多提示一次；
 * 3. 用户从设置页返回后刷新真实状态，界面据此显示「提醒可能延迟」。
 *
 * 「当前是否已授权」通过 [canScheduleExactAlarms] 注入，便于 JVM 单元测试。
 */
class ExactAlarmPermissionViewModel(
    private val repository: AppRepository,
    private val canScheduleExactAlarms: () -> Boolean,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : ViewModel() {

    private val _state = MutableStateFlow(ExactAlarmPermissionUiState())
    val state: StateFlow<ExactAlarmPermissionUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadInitialState() }
    }

    private suspend fun loadInitialState() {
        val granted = canScheduleExactAlarms()
        val askedBefore = repository.wasExactAlarmPermissionAsked()
        val shouldAsk = ExactAlarmPermissionPolicy.shouldAskOnFirstLaunch(
            sdkInt = sdkInt,
            exactAlarmGranted = granted,
            askedBefore = askedBefore,
        )
        if (shouldAsk) {
            // 先落盘再弹层：用户中途杀进程，下次冷启动也不会再问一遍。
            repository.markExactAlarmPermissionAsked()
        }
        _state.value = ExactAlarmPermissionUiState(
            exactAlarmGranted = granted,
            showFirstLaunchPrompt = shouldAsk,
            isLoaded = true,
        )
    }

    /** 用户点「去开启」：先收起弹层，随后由界面跳转系统设置。 */
    fun onPromptAccepted() {
        _state.update { it.copy(showFirstLaunchPrompt = false) }
    }

    /** 用户点「暂不」：收起弹层，提醒继续以降级方式工作。 */
    fun onPromptDeclined() {
        _state.update { it.copy(showFirstLaunchPrompt = false) }
    }

    /** 从系统设置页返回时刷新，用户可能刚打开了「闹钟和提醒」开关。 */
    fun refresh() {
        viewModelScope.launch {
            val granted = canScheduleExactAlarms()
            _state.update { it.copy(exactAlarmGranted = granted) }
        }
    }

    companion object {
        /** 手动依赖注入的工厂：Repository + 权限读取函数由调用方传入。 */
        fun factory(
            repository: AppRepository,
            canScheduleExactAlarms: () -> Boolean,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExactAlarmPermissionViewModel(repository, canScheduleExactAlarms) }
        }
    }
}
