package com.lyon.justtodo.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.ui.category.CategoryManagementScreen
import com.lyon.justtodo.ui.category.CategoryManagementViewModel
import com.lyon.justtodo.ui.detail.TaskDetailScreen
import com.lyon.justtodo.ui.detail.TaskDetailViewModel
import com.lyon.justtodo.ui.edit.TaskEditScreen
import com.lyon.justtodo.ui.edit.TaskEditViewModel
import com.lyon.justtodo.ui.home.HomeScreen
import com.lyon.justtodo.ui.home.HomeViewModel
import com.lyon.justtodo.ui.settings.AboutScreen
import com.lyon.justtodo.ui.settings.SettingsScreen
import com.lyon.justtodo.ui.settings.SettingsViewModel
import com.lyon.justtodo.ui.stats.StatsScreen
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.TextSub

/**
 * 应用导航骨架：底部三 Tab + 全屏页面路由（需求文档 7.2）。
 *
 * - 一级页面：任务（首页）/ 统计 / 设置，显示底部导航栏；
 * - 编辑页等全屏页面压栈显示，隐藏底部导航栏，返回后回到原页面；
 * - [navController] 由调用方持有，便于 Activity 处理通知跳转与前台提醒弹窗的「查看」。
 *
 * @param navController 导航控制器
 * @param homeViewModel 首页 ViewModel（跨 Tab 复用，切换 Tab 不丢数据）
 * @param repository 数据仓库，供编辑页 ViewModel 使用
 * @param exactAlarmAvailable 是否已获得「闹钟和提醒」权限，编辑页据此提示提醒可能延迟
 * @param notificationsAllowed 系统通知权限是否可用，详情页据此提示通知已关闭
 * @param showNotificationBanner 通知不可用时首页是否显示常驻提示条
 * @param onNotificationSettingsClick 提示条「去设置」的点击回调
 */
@Composable
fun JustToDoApp(
    navController: NavHostController,
    homeViewModel: HomeViewModel,
    repository: AppRepository,
    exactAlarmAvailable: Boolean,
    notificationsAllowed: Boolean = true,
    showNotificationBanner: Boolean,
    onNotificationSettingsClick: () -> Unit,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // 只有一级页面显示底部导航栏；编辑页等压栈页面全屏显示。
    val showBottomBar = currentRoute == null ||
        TopLevelDestination.entries.any { it.route == currentRoute }

    Scaffold(
        containerColor = Bg,
        // 系统栏 inset 由各页面自己处理：首页 Header 处理状态栏，NavigationBar 处理导航栏。
        // 这里清零，避免 Scaffold 再给内容区加一份状态栏/导航栏留白。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                AppBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { route -> navController.navigateToTopLevel(route) },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoutes.HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(AppRoutes.HOME) {
                HomeScreen(
                    viewModel = homeViewModel,
                    showNotificationBanner = showNotificationBanner,
                    onNotificationSettingsClick = onNotificationSettingsClick,
                    onOpenEditor = { taskId -> navController.navigate(AppRoutes.edit(taskId)) },
                    onOpenCategoryManagement = { navController.navigate(AppRoutes.CATEGORIES) },
                    onOpenDetail = { taskId -> navController.navigate(AppRoutes.detail(taskId)) },
                )
            }

            composable(AppRoutes.STATS) {
                StatsScreen(homeViewModel = homeViewModel)
            }

            composable(AppRoutes.SETTINGS) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.factory(repository),
                )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onOpenCategoryManagement = { navController.navigate(AppRoutes.CATEGORIES) },
                    onOpenAbout = { navController.navigate(AppRoutes.ABOUT) },
                )
            }

            composable(AppRoutes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }

            composable(AppRoutes.CATEGORIES) {
                val categoryViewModel: CategoryManagementViewModel = viewModel(
                    factory = CategoryManagementViewModel.factory(repository),
                )
                CategoryManagementScreen(
                    viewModel = categoryViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = AppRoutes.EDIT,
                arguments = listOf(
                    navArgument(AppRoutes.ARG_TASK_ID) {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                ),
            ) { entry ->
                val taskId = entry.arguments
                    ?.getLong(AppRoutes.ARG_TASK_ID)
                    ?.takeIf { it > 0L }
                // 每次进入编辑页都有独立的 NavBackStackEntry 作为 ViewModelStoreOwner，
                // 因此会拿到全新的 TaskEditViewModel，不会复用上次保存后的状态。
                val editViewModel: TaskEditViewModel = viewModel(
                    factory = TaskEditViewModel.factory(
                        repository = repository,
                        taskId = taskId,
                    ),
                )
                TaskEditScreen(
                    viewModel = editViewModel,
                    exactAlarmAvailable = exactAlarmAvailable,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }

            composable(
                route = AppRoutes.DETAIL,
                arguments = listOf(
                    navArgument(AppRoutes.ARG_TASK_ID) {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                ),
            ) { entry ->
                val taskId = entry.arguments
                    ?.getLong(AppRoutes.ARG_TASK_ID)
                    ?.takeIf { it > 0L }
                    ?: 0L
                // 每个详情页条目拥有独立的 ViewModelStoreOwner，切换任务不会串数据。
                val detailViewModel: TaskDetailViewModel = viewModel(
                    factory = TaskDetailViewModel.factory(repository, taskId),
                )
                TaskDetailScreen(
                    viewModel = detailViewModel,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(AppRoutes.edit(id)) },
                    onDeleted = { navController.popBackStack() },
                    notificationsAllowed = notificationsAllowed,
                    exactAlarmAvailable = exactAlarmAvailable,
                )
            }
        }
    }
}

/**
 * 底部 Tab 切换。
 *
 * 回退到起始页并保存/恢复各 Tab 的状态：切回来时列表滚动位置不丢，
 * 重复点击当前 Tab 不会重复入栈。
 */
private fun NavHostController.navigateToTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** 底部导航栏：任务 / 统计 / 设置。 */
@Composable
private fun AppBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit,
) {
    NavigationBar(
        containerColor = CardBg,
        tonalElevation = 0.dp,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = { onSelect(destination.route) },
                icon = { Icon(destination.icon, contentDescription = destination.label) },
                label = { Text(destination.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Indigo,
                    selectedTextColor = Indigo,
                    indicatorColor = Indigo.copy(alpha = 0.12f),
                    unselectedIconColor = TextSub,
                    unselectedTextColor = TextSub,
                ),
            )
        }
    }
}
