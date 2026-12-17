package com.lyon.justtodo.ui.home

import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.ui.stats.QuickFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 首页状态筛选（BR-4.2）与统计卡快捷筛选（T44）的纯函数测试。
 *
 * 基准数据与 TaskStatsCalculatorTest 一致：基准日 2026-12-09（周三），
 * 本周为 2026-12-07 至 2026-12-14。
 */
class TaskFiltersTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val now: Long = millisOf(2026, 12, 9, 15, 0)

    private fun millisOf(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = LocalDateTime.of(year, month, day, hour, minute)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    private fun task(
        id: Long,
        dueAt: Long?,
        status: Int = TaskStatus.NOT_STARTED,
        completedAt: Long? = null,
    ): Task = Task(id = id, title = "任务 $id", dueAt = dueAt, status = status, completedAt = completedAt)

    private fun baselineTasks(): List<Task> = listOf(
        task(1, millisOf(2026, 12, 9, 18, 0)),
        task(2, millisOf(2026, 12, 9, 21, 0), status = TaskStatus.IN_PROGRESS),
        task(3, millisOf(2026, 12, 9, 20, 0)),
        task(4, millisOf(2026, 12, 4, 19, 0)),
        task(
            5, millisOf(2026, 12, 7, 20, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 7, 20, 40),
        ),
        task(
            6, millisOf(2026, 12, 6, 21, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 6, 22, 10),
        ),
        task(
            7, millisOf(2026, 12, 12, 10, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 12, 9, 20),
        ),
        task(8, millisOf(2026, 12, 14, 21, 0)),
        task(9, null),
        task(
            10, millisOf(2026, 12, 9, 12, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 9, 11, 35),
        ),
    )

    @Test
    fun filterByStatus_matchesBaselineCounts() {
        val tasks = baselineTasks()

        assertEquals(10, TaskFilters.filter(tasks, Filter.ALL, null, now, zone).size)
        // 未完成 = 0 未开始 + 1 进行中（视图概念）
        assertEquals(
            setOf(1L, 2L, 3L, 4L, 8L, 9L),
            TaskFilters.filter(tasks, Filter.UNFINISHED, null, now, zone).map { it.id }.toSet(),
        )
        assertEquals(
            listOf(2L),
            TaskFilters.filter(tasks, Filter.IN_PROGRESS, null, now, zone).map { it.id },
        )
        assertEquals(
            setOf(5L, 6L, 7L, 10L),
            TaskFilters.filter(tasks, Filter.COMPLETED, null, now, zone).map { it.id }.toSet(),
        )
    }

    @Test
    fun matchesStatus_unknownStatusHandledSafely() {
        val unknown = task(99, null, status = 7)

        assertTrue(TaskFilters.matchesStatus(unknown, Filter.ALL))
        assertTrue(TaskFilters.matchesStatus(unknown, Filter.UNFINISHED))
        assertFalse(TaskFilters.matchesStatus(unknown, Filter.IN_PROGRESS))
        assertFalse(TaskFilters.matchesStatus(unknown, Filter.COMPLETED))
    }

    @Test
    fun quickFilter_today_includesCompletedAndMatchesBaselineCount() {
        val tasks = baselineTasks()

        val today = TaskFilters.filter(tasks, Filter.ALL, QuickFilter.TODAY, now, zone)

        assertEquals(setOf(1L, 2L, 3L, 10L), today.map { it.id }.toSet())
        assertEquals(4, today.size)
    }

    @Test
    fun quickFilter_overdue_onlyIncompletePastDueMatchesBaselineCount() {
        val tasks = baselineTasks()

        val overdue = TaskFilters.filter(tasks, Filter.ALL, QuickFilter.OVERDUE, now, zone)

        assertEquals(listOf(4L), overdue.map { it.id })
    }

    @Test
    fun quickFilter_week_matchesBaselineCount() {
        val tasks = baselineTasks()

        val week = TaskFilters.filter(tasks, Filter.ALL, QuickFilter.WEEK, now, zone)

        assertEquals(setOf(1L, 2L, 3L, 5L, 7L, 10L), week.map { it.id }.toSet())
        assertEquals(6, week.size)
    }

    @Test
    fun filter_combinesQuickFilterAndStatus() {
        val tasks = baselineTasks()

        // 今日待办 + 已完成 → 只有 T-10
        assertEquals(
            listOf(10L),
            TaskFilters.filter(tasks, Filter.COMPLETED, QuickFilter.TODAY, now, zone).map { it.id },
        )
        // 今日待办 + 进行中 → 只有 T-02
        assertEquals(
            listOf(2L),
            TaskFilters.filter(tasks, Filter.IN_PROGRESS, QuickFilter.TODAY, now, zone).map { it.id },
        )
        // 今日待办 + 未完成 → 3 条（不含已完成的 T-10）
        assertEquals(3, TaskFilters.filter(tasks, Filter.UNFINISHED, QuickFilter.TODAY, now, zone).size)
        // 逾期 + 已完成 → 空
        assertTrue(TaskFilters.filter(tasks, Filter.COMPLETED, QuickFilter.OVERDUE, now, zone).isEmpty())
        // null 快捷筛选不改变结果
        assertEquals(
            listOf(2L),
            TaskFilters.filter(tasks, Filter.IN_PROGRESS, null, now, zone).map { it.id },
        )
    }

    @Test
    fun quickFilters_excludeTasksWithoutDueDate() {
        val noDue = task(1, null, status = TaskStatus.NOT_STARTED)

        for (quick in QuickFilter.entries) {
            assertFalse(
                "$quick 不应匹配无到期时间的任务",
                TaskFilters.matchesQuickFilter(noDue, quick, now, zone),
            )
        }
        assertTrue(TaskFilters.matchesQuickFilter(noDue, null, now, zone))
    }

    @Test
    fun quickFilter_overdue_dueExactlyNowIsNotOverdue() {
        val exactlyNow = task(1, now)
        val past = task(2, now - 1)

        assertFalse(TaskFilters.matchesQuickFilter(exactlyNow, QuickFilter.OVERDUE, now, zone))
        assertTrue(TaskFilters.matchesQuickFilter(past, QuickFilter.OVERDUE, now, zone))
    }

    @Test
    fun quickFilter_week_usesMondayBoundaries() {
        val mondayStart = task(1, millisOf(2026, 12, 7, 0, 0))
        val nextMondayStart = task(2, millisOf(2026, 12, 14, 0, 0))

        assertTrue(TaskFilters.matchesQuickFilter(mondayStart, QuickFilter.WEEK, now, zone))
        assertFalse(TaskFilters.matchesQuickFilter(nextMondayStart, QuickFilter.WEEK, now, zone))
    }

    @Test
    fun filterLabels_matchRequirementCopy() {
        assertEquals(listOf("全部", "未完成", "进行中", "已完成"), Filter.entries.map { it.label })
    }
}
