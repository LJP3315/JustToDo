package com.lyon.justtodo.ui.permission

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.domain.notification.NotificationPermissionPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 通知权限相关界面状态。
 *
 * @property notificationsEnabled 当前是否真的能发出系统通知（运行时权限 + 系统通知总开关）
 * @property showFirstLaunchPrompt 是否显示首次进入时的「为什么要通知」说明弹层
 * @property showBanner 是否在首页显示「通知已关闭」常驻提示条
 * @property requestInFlight 系统授权框是否正在展示；用于避免下一个权限引导叠在系统框上
 * @property isLoaded 是否已完成首次状态读取；避免两个权限引导的加载顺序造成闪屏
 */
data class NotificationPermissionUiState(
    val notificationsEnabled: Boolean = false,
    val showFirstLaunchPrompt: Boolean = false,
    val showBanner: Boolean = false,
    val requestInFlight: Boolean = false,
    val isLoaded: Boolean = false,
)

/**
 * 通知权限的协调器。
 *
 * 只处理「什么时候申请、拒绝后怎么降级」这一件事：
 * 1. 首次进入且设置表里没有申请记录时，先展示说明弹层，再由界面拉起系统授权框；
 * 2. 申请记录会先落盘再弹窗，保证每次安装最多只弹一次系统框（BR-3.8）；
 * 3. 用户拒绝后不再重复弹窗，只在首页保留提示条，点击可跳到系统通知设置；
 * 4. 每次回到前台刷新真实状态，覆盖「用户去系统设置里手动打开/关闭通知」的情况。
 *
 * 「当前是否已授权」通过 [isGranted] 注入，而不是在 ViewModel 里直接读 Context，
 * 这样 JVM 单元测试可以构造「已授权 / 未授权」两种场景（NFR-T1）。
 */
class NotificationPermissionViewModel(
    private val repository: AppRepository,
    private val isGranted: () -> Boolean,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : ViewModel() {

    private val _state = MutableStateFlow(NotificationPermissionUiState())
    val state: StateFlow<NotificationPermissionUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadInitialState() }
    }

    private suspend fun loadInitialState() {
        val granted = isGranted()
        val askedBefore = repository.wasNotificationPermissionAsked()
        val shouldAsk = NotificationPermissionPolicy.shouldAskOnFirstLaunch(
            sdkInt = sdkInt,
            notificationsEnabled = granted,
            askedBefore = askedBefore,
        )
        if (shouldAsk) {
            // 先落盘再展示：用户在系统授权框上慢慢犹豫甚至杀进程，也不会导致下次冷启动再问一遍。
            repository.markNotificationPermissionAsked()
        }
        _state.value = NotificationPermissionUiState(
            notificationsEnabled = granted,
            showFirstLaunchPrompt = shouldAsk,
            showBanner = NotificationPermissionPolicy.shouldShowBanner(granted) && !shouldAsk,
            isLoaded = true,
        )
    }

    /** 用户在说明弹层点「开启通知」：先收起弹层，随后由界面调用系统权限请求。 */
    fun onPromptAccepted() {
        _state.update { it.copy(showFirstLaunchPrompt = false, requestInFlight = true) }
    }

    /** 用户在说明弹层点「暂不」：收起弹层，改为常驻提示条。 */
    fun onPromptDeclined() {
        _state.update {
            it.copy(
                showFirstLaunchPrompt = false,
                showBanner = NotificationPermissionPolicy.shouldShowBanner(it.notificationsEnabled),
            )
        }
    }

    /** 系统授权框返回（允许或拒绝）后调用，重新读取真实权限状态。 */
    fun onPermissionResult() {
        _state.update { it.copy(showFirstLaunchPrompt = false, requestInFlight = false) }
        refresh()
    }

    /** 回到前台时刷新：用户可能刚从系统设置页手动打开或关闭了通知。 */
    fun refresh() {
        viewModelScope.launch {
            val granted = isGranted()
            _state.update {
                it.copy(
                    notificationsEnabled = granted,
                    showBanner = NotificationPermissionPolicy.shouldShowBanner(granted) &&
                        !it.showFirstLaunchPrompt,
                )
            }
        }
    }

    companion object {
        /** 手动依赖注入的工厂：Repository + 权限读取函数由调用方传入。 */
        fun factory(
            repository: AppRepository,
            isGranted: () -> Boolean,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { NotificationPermissionViewModel(repository, isGranted) }
        }
    }
}
