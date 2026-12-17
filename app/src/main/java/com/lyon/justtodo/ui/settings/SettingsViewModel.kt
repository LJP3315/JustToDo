package com.lyon.justtodo.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.domain.model.AppSettings
import com.lyon.justtodo.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 设置页界面状态（SR-1 / SR-3）。
 *
 * @property loading 首次读取设置中
 * @property settings 当前设置值（默认提前量、通知开关、主题）
 * @property busy 是否有写操作进行中，界面据此禁用重复点击
 * @property message 操作结果提示；null 表示不提示
 */
data class SettingsUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val busy: Boolean = false,
    val message: String? = null,
)

/**
 * 设置页 ViewModel。
 *
 * 设置值直接观察 Repository 的 settings 流，写操作经 Repository 落库后
 * 界面会自动拿到最新值；清空数据与注入基线数据的结果通过 [SettingsUiState.message]
 * 提示用户。
 */
class SettingsViewModel(
    private val repository: AppRepository,
) : ViewModel() {

    private val busy = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.observeSettings(),
        busy,
        message,
    ) { settings, isBusy, msg ->
        SettingsUiState(
            loading = false,
            settings = settings,
            busy = isBusy,
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setDefaultRemindOffsetMin(minutes: Int) {
        launchAction {
            repository.setDefaultRemindOffsetMin(minutes)
            null
        }
    }

    fun setNotificationEnabled(enabled: Boolean) {
        launchAction {
            repository.setNotificationEnabled(enabled)
            if (enabled) "已开启到期通知" else "已关闭到期通知，已有提醒已取消"
        }
    }

    fun setTheme(mode: ThemeMode) {
        launchAction {
            repository.setTheme(mode)
            null
        }
    }

    /** 清空所有数据（SR-3）；二次确认由界面负责。 */
    fun clearAllData() {
        launchAction {
            repository.clearAllData()
            "已清空全部数据，并恢复内置分类与默认设置"
        }
    }

    /** Debug 入口：注入 SRS 6.5 的 10 条基线任务。 */
    fun injectBaselineData() {
        launchAction {
            repository.injectBaselineData()
            "已注入 10 条基线任务（基准日 2026-12-09）"
        }
    }

    fun clearMessage() {
        message.value = null
    }

    /**
     * 串行执行写操作并把结果转成提示文案；异常在这里兜底，界面不崩溃（SR-4）。
     *
     * @param action 返回要展示的提示文案；null 表示静默成功
     */
    private fun launchAction(action: suspend () -> String?) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            try {
                action()?.let { message.value = it }
            } catch (e: Exception) {
                message.value = "操作失败：${e.message ?: "未知错误"}"
            } finally {
                busy.value = false
            }
        }
    }

    companion object {
        fun factory(repository: AppRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(repository) }
        }
    }
}
