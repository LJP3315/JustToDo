package com.lyon.justtodo.ui.home

import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.ui.stats.QuickFilter
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * 列表状态筛选条件（FR-4 / BR-4.2）。
 *
 * 取值按需求文案：全部 / 未完成 / 进行中 / 已完成。
 * 其中「未完成」是视图概念（status ∈ {0, 1}），不是独立的任务状态（BR-4.2）。
 */
enum class Filter(val label: String) {
    ALL("全部"),
    UNFINISHED("未完成"),
    IN_PROGRESS("进行中"),
    COMPLETED("已完成"),
}

/**
 * 首页/统计页的筛选纯函数，供界面与单测共用。
 */
internal object TaskFilters {

    /** 状态筛选：全部 / 未完成（0、1）/ 进行中（1）/ 已完成（2）。 */
    fun matchesStatus(task: Task, filter: Filter): Boolean = when (filter) {
        Filter.ALL -> true
        Filter.UNFINISHED -> task.status != TaskStatus.COMPLETED
        Filter.IN_PROGRESS -> task.status == TaskStatus.IN_PROGRESS
        Filter.COMPLETED -> task.status == TaskStatus.COMPLETED
    }

    /**
     * 统计卡快捷筛选（T44）：
     * - 今日待办：到期时间落在本地今天（含已完成，BR-4.6 默认折叠）；
     * - 逾期：未完成且到期时间早于当前时刻（BR-4.3）；
     * - 本周到期：到期时间落在本地自然周（周一 00:00 至下周一 00:00）。
     *
     * @param zone 测试时显式传入，生产环境用设备时区
     */
    fun matchesQuickFilter(
        task: Task,
        quickFilter: QuickFilter?,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (quickFilter == null) return true
        return when (quickFilter) {
            QuickFilter.TODAY -> {
                val dueAt = task.dueAt ?: return false
                val dueDate = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
                val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
                dueDate == today
            }

            QuickFilter.OVERDUE -> {
                val dueAt = task.dueAt ?: return false
                task.status != TaskStatus.COMPLETED && dueAt < nowMillis
            }

            QuickFilter.WEEK -> {
                val dueAt = task.dueAt ?: return false
                val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
                val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val startMillis = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
                val endMillis = weekStart.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
                dueAt >= startMillis && dueAt < endMillis
            }
        }
    }

    /** 组合筛选：快捷筛选与状态筛选同时满足。 */
    fun filter(
        tasks: List<Task>,
        status: Filter,
        quickFilter: QuickFilter?,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Task> = tasks.filter { task ->
        matchesStatus(task, status) && matchesQuickFilter(task, quickFilter, nowMillis, zone)
    }
}
