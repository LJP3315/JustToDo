package com.lyon.justtodo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.lyon.justtodo.domain.model.AppSettings
import com.lyon.justtodo.domain.model.ThemeMode
import com.lyon.justtodo.notification.AppVisibility
import com.lyon.justtodo.notification.ExactAlarmPermission
import com.lyon.justtodo.notification.ForegroundReminderBus
import com.lyon.justtodo.notification.NotificationPermission
import com.lyon.justtodo.ui.home.HomeViewModel
import com.lyon.justtodo.ui.navigation.AppRoutes
import com.lyon.justtodo.ui.navigation.JustToDoApp
import com.lyon.justtodo.ui.permission.ExactAlarmPermissionDialog
import com.lyon.justtodo.ui.permission.ExactAlarmPermissionViewModel
import com.lyon.justtodo.ui.permission.NotificationPermissionDialog
import com.lyon.justtodo.ui.permission.NotificationPermissionViewModel
import com.lyon.justtodo.ui.reminder.ReminderDialog
import com.lyon.justtodo.ui.theme.JustToDoTheme

/**
 * 应用唯一 Activity。
 *
 * 负责搭 Compose 环境与系统权限请求：
 * - 首页状态由 [HomeViewModel] 持有；
 * - 通知权限由 [NotificationPermissionViewModel] 协调，系统授权框必须由 Activity 的
 *   ActivityResultLauncher 发起，所以在这里注册 launcher。
 */
class MainActivity : ComponentActivity() {

    /** 从提醒通知点进来时要打开的任务 id；0 表示没有待处理的通知跳转。 */
    private var pendingTaskId by mutableStateOf(0L)

    /** 每次收到「打开任务」请求就 +1，Compose 侧据此触发一次打开动作。 */
    private var pendingTaskRequest by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 冷启动时先解析通知带来的任务 id，再进入 Compose。
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        setContent {
            val application = LocalContext.current.applicationContext as JustToDoApplication
            // 主题设置来自数据库；使用 CollectAsStateWithLifecycle 便于前后台切换时自动恢复收集。
            val settingsFlow = remember(application) { application.repository.observeSettings() }
            val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            JustToDoTheme(darkTheme = darkTheme) {
                val homeViewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(application.repository)
                )
                val permissionViewModel: NotificationPermissionViewModel = viewModel(
                    factory = NotificationPermissionViewModel.factory(
                        repository = application.repository,
                        isGranted = { NotificationPermission.isGranted(application) },
                    )
                )
                val exactAlarmViewModel: ExactAlarmPermissionViewModel = viewModel(
                    factory = ExactAlarmPermissionViewModel.factory(
                        repository = application.repository,
                        canScheduleExactAlarms = {
                            ExactAlarmPermission.canScheduleExactAlarms(application)
                        },
                    )
                )
                val permissionState by permissionViewModel.state.collectAsStateWithLifecycle()
                val exactAlarmState by exactAlarmViewModel.state.collectAsStateWithLifecycle()
                // 前台到点的提醒：由广播接收器放进事件通道，这里弹对话框。
                val foregroundReminder by ForegroundReminderBus.task.collectAsStateWithLifecycle()

                // 用户在设置中关闭通知时，立刻收起已经弹出的前台提醒对话框。
                LaunchedEffect(settings.notificationEnabled) {
                    if (!settings.notificationEnabled) ForegroundReminderBus.dismiss()
                }

                // 系统授权框必须挂在 Activity 上；结果回调里再读一次真实状态。
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { permissionViewModel.onPermissionResult() }

                // 从系统设置页返回时刷新：用户可能刚刚打开了通知或精确闹钟。
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    permissionViewModel.refresh()
                    exactAlarmViewModel.refresh()
                }

                val navController = rememberNavController()

                // 从提醒通知点进来时，直接打开对应任务的详情页（P3）。
                // popUpTo(HOME) 保证从通知打开的页面按返回键时回到任务列表，而不是退出应用。
                val openRequest = pendingTaskRequest
                LaunchedEffect(openRequest) {
                    if (openRequest > 0) {
                        navController.navigate(AppRoutes.detail(pendingTaskId)) {
                            popUpTo(AppRoutes.HOME)
                        }
                    }
                }

                JustToDoApp(
                    navController = navController,
                    homeViewModel = homeViewModel,
                    repository = application.repository,
                    exactAlarmAvailable = exactAlarmState.exactAlarmGranted,
                    notificationsAllowed = if (permissionState.isLoaded) {
                        permissionState.notificationsEnabled
                    } else {
                        true
                    },
                    showNotificationBanner = permissionState.showBanner,
                    onNotificationSettingsClick = {
                        NotificationPermission.openNotificationSettings(application)
                    },
                )

                if (permissionState.showFirstLaunchPrompt) {
                    NotificationPermissionDialog(
                        onAllow = {
                            // 先收起说明弹层，再拉起系统授权框，避免两层弹窗叠在一起。
                            permissionViewModel.onPromptAccepted()
                            permissionLauncher.launch(NotificationPermission.POST_NOTIFICATIONS)
                        },
                        onDismiss = permissionViewModel::onPromptDeclined,
                    )
                } else if (permissionState.isLoaded &&
                    exactAlarmState.isLoaded &&
                    !permissionState.requestInFlight &&
                    exactAlarmState.showFirstLaunchPrompt
                ) {
                    // 通知权限处理完（系统框已关闭）后，再引导精确闹钟，两个引导不叠在一起。
                    ExactAlarmPermissionDialog(
                        onOpenSettings = {
                            exactAlarmViewModel.onPromptAccepted()
                            ExactAlarmPermission.openSettings(application)
                        },
                        onDismiss = exactAlarmViewModel::onPromptDeclined,
                    )
                }

                // 应用在前台时到点：弹应用内对话框，而不是发系统通知（BR-3.6）。
                foregroundReminder?.let { task ->
                    ReminderDialog(
                        task = task,
                        onComplete = {
                            homeViewModel.completeTask(task.id)
                            ForegroundReminderBus.dismiss()
                        },
                        onSnooze = {
                            homeViewModel.snoozeTask(task.id)
                            ForegroundReminderBus.dismiss()
                        },
                        onView = {
                            navController.navigate(AppRoutes.detail(task.id)) {
                                popUpTo(AppRoutes.HOME)
                            }
                            ForegroundReminderBus.dismiss()
                        },
                        onDismiss = ForegroundReminderBus::dismiss,
                    )
                }
            }
        }
    }

    /** 应用在前台时用户又点了一条通知，Activity 走 onNewIntent（singleTop）。 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        // 提醒接收器据此决定「弹应用内对话框」还是「发系统通知」。
        AppVisibility.onStart()
    }

    override fun onStop() {
        AppVisibility.onStop()
        super.onStop()
    }

    /**
     * 解析通知里的任务 id，并立刻移除 extra。
     *
     * 屏幕旋转会重新执行 onCreate，不清掉 extra 的话会再次打开详情页。
     */
    private fun handleNotificationIntent(intent: Intent?) {
        val taskId = intent?.getLongExtra(EXTRA_TASK_ID, 0L) ?: 0L
        if (taskId <= 0L) return
        pendingTaskId = taskId
        pendingTaskRequest += 1
        intent?.removeExtra(EXTRA_TASK_ID)
    }

    companion object {
        /** 通知点击时携带的任务 id。 */
        const val EXTRA_TASK_ID = "com.lyon.justtodo.extra.TASK_ID"
    }
}
