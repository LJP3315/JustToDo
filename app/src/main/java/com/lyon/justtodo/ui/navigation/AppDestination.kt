package com.lyon.justtodo.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 应用内全部路由（需求文档 7.2 导航结构）。
 *
 * 包含三个一级 Tab、任务编辑页与分类管理页；任务详情等页面在后续任务中
 * 以独立路由挂到同一个 NavHost 上。
 */
object AppRoutes {
    /** 任务列表（首页，P1）。 */
    const val HOME = "home"

    /** 统计页（P5）。 */
    const val STATS = "stats"

    /** 设置页（P6）。 */
    const val SETTINGS = "settings"

    /**
     * 任务编辑页（P2），新建与编辑共用。
     *
     * `taskId` 为可选查询参数：不带参数表示新建，带 id 表示编辑对应任务。
     */
    const val EDIT = "edit?taskId={taskId}"

    /** 编辑页路由里任务 id 的参数名。 */
    const val ARG_TASK_ID = "taskId"

    /** 分类管理页（P4），全屏压栈显示。 */
    const val CATEGORIES = "categories"

    /** 任务详情页（P3 / T40），全屏压栈显示。 */
    const val DETAIL = "detail?taskId={taskId}"

    /** 关于页（SR-5），全屏压栈显示。 */
    const val ABOUT = "about"

    /**
     * 生成编辑页路由。
     *
     * @param taskId 要编辑的任务 id；null 或非正数表示新建任务
     */
    fun edit(taskId: Long? = null): String =
        if (taskId == null || taskId <= 0L) "edit" else "edit?taskId=$taskId"

    /** 生成任务详情页路由。 */
    fun detail(taskId: Long): String = "detail?taskId=$taskId"
}

/**
 * 底部导航的三个一级页面。
 *
 * @property route 对应 [AppRoutes] 中的路由
 * @property label 底部导航文案
 * @property icon 底部导航图标
 */
enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    TASKS(AppRoutes.HOME, "任务", Icons.Filled.Home),
    STATS(AppRoutes.STATS, "统计", Icons.Filled.DateRange),
    SETTINGS(AppRoutes.SETTINGS, "设置", Icons.Filled.Settings),
}
