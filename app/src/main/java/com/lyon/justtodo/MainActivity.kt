package com.lyon.justtodo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.justtodo.notification.AppVisibility
import com.lyon.justtodo.notification.ExactAlarmPermission
import com.lyon.justtodo.notification.ForegroundReminderBus
import com.lyon.justtodo.notification.NotificationPermission
import com.lyon.justtodo.ui.edit.TaskEditScreen
import com.lyon.justtodo.ui.edit.TaskEditViewModel
import com.lyon.justtodo.ui.home.HomeScreen
import com.lyon.justtodo.ui.home.HomeViewModel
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
            JustToDoTheme {
                val application = LocalContext.current.applicationContext as JustToDoApplication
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

                // 系统授权框必须挂在 Activity 上；结果回调里再读一次真实状态。
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { permissionViewModel.onPermissionResult() }

                // 从系统设置页返回时刷新：用户可能刚刚打开了通知或精确闹钟。
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    permissionViewModel.refresh()
                    exactAlarmViewModel.refresh()
                }

                // 轻量页面切换：editorOpen 为 true 时显示编辑页，否则显示首页。
                // 暂时不引入 Navigation Compose，单 Activity 两个页面用状态切换足够。
                var editorOpen by rememberSaveable { mutableStateOf(false) }
                var editingTaskId by rememberSaveable { mutableStateOf(0L) }
                // 每次打开编辑页都换一个 session key，确保拿到全新的 ViewModel，
                // 避免上一次保存后 finished = true 的状态被复用。
                var editorSession by rememberSaveable { mutableStateOf(0) }

                // 从提醒通知点进来时，直接打开对应任务；详情页完成前先复用编辑页。
                val openRequest = pendingTaskRequest
                LaunchedEffect(openRequest) {
                    if (openRequest > 0) {
                        editingTaskId = pendingTaskId
                        editorSession += 1
                        editorOpen = true
                    }
                }

                if (editorOpen) {
                    val editViewModel: TaskEditViewModel = viewModel(
                        key = "task-edit-$editorSession",
                        factory = TaskEditViewModel.factory(
                            repository = application.repository,
                            taskId = editingTaskId.takeIf { it > 0L },
                        ),
                    )
                    TaskEditScreen(
                        viewModel = editViewModel,
                        exactAlarmAvailable = exactAlarmState.exactAlarmGranted,
                        onBack = { editorOpen = false },
                        onSaved = { editorOpen = false },
                    )
                } else {
                    HomeScreen(
                        viewModel = homeViewModel,
                        showNotificationBanner = permissionState.showBanner,
                        onNotificationSettingsClick = {
                            NotificationPermission.openNotificationSettings(application)
                        },
                        onOpenEditor = { taskId ->
                            editingTaskId = taskId ?: 0L
                            editorSession += 1
                            editorOpen = true
                        },
                    )
                }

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
                            editingTaskId = task.id
                            editorSession += 1
                            editorOpen = true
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
     * 屏幕旋转会重新执行 onCreate，不清掉 extra 的话会再次打开编辑页。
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
