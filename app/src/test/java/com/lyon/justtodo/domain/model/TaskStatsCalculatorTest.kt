package com.lyon.justtodo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 首页统计口径（T43 / BR-4.5 / 表 6-8 / AC-4.3）的纯函数测试。
 *
 * 使用需求文档的基准数据：基准日 2026-12-09（周三），
 * 本周为 2026-12-07（周一）00:00 至 2026-12-14（周一）00:00。
 */
class TaskStatsCalculatorTest {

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
        title: String,
        dueAt: Long?,
        status: Int = TaskStatus.NOT_STARTED,
        completedAt: Long? = null,
    ): Task = Task(
        id = id,
        title = title,
        dueAt = dueAt,
        status = status,
        completedAt = completedAt,
    )

    /** 需求文档表 6-8 / AC-4.3：今日待办 4、逾期 1、本周完成率 50%（3/6）。 */
    private fun baselineTasks(): List<Task> = listOf(
        task(1, "提交移动应用实验报告", millisOf(2026, 12, 9, 18, 0)),
        task(2, "背 30 个单词", millisOf(2026, 12, 9, 21, 0), status = TaskStatus.IN_PROGRESS),
        task(3, "小组周会（讨论分工）", millisOf(2026, 12, 9, 20, 0)),
        task(4, "买牛奶", millisOf(2026, 12, 4, 19, 0)),
        task(
            5, "健身 30 分钟", millisOf(2026, 12, 7, 20, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 7, 20, 40),
        ),
        task(
            6, "复习 Compose 状态管理", millisOf(2026, 12, 6, 21, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 6, 22, 10),
        ),
        task(
            7, "缴纳话费", millisOf(2026, 12, 12, 10, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 12, 9, 20),
        ),
        task(8, "读《Android 编程权威指南》第 8 章", millisOf(2026, 12, 14, 21, 0)),
        task(9, "学 Ktor", null),
        task(
            10, "整理课程设计文档模板", millisOf(2026, 12, 9, 12, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 9, 11, 35),
        ),
    )

    @Test
    fun calculate_baselineData_matchesAcceptanceCriteria() {
        val stats = TaskStatsCalculator.calculate(baselineTasks(), now, zone)

        // 今日到期含已完成任务 T-10（表 6-8 口径 4）
        assertEquals(4, stats.todayDueCount)
        // 仅 T-04 未完成且已过期
        assertEquals(1, stats.overdueCount)
        // 本周到期：T-01/02/03/05/07/10；T-04、T-06 在上周，T-08 在下周一，T-09 无到期
        assertEquals(6, stats.weekDueCount)
        // 本周到期且已完成：T-05/07/10；T-06 上周到期（上周完成），不在分母也不在分子
        assertEquals(3, stats.weekCompletedCount)
        assertEquals(50, stats.weekCompletionRatePercent)
    }

    @Test
    fun calculate_emptyTasks_returnsZerosAndZeroRate() {
        val stats = TaskStatsCalculator.calculate(emptyList(), now, zone)

        assertEquals(TaskStats(0, 0, 0, 0), stats)
        assertEquals(0, stats.weekCompletionRatePercent)
    }

    @Test
    fun calculate_weekCompleted_onlyCountsTasksDueThisWeek() {
        val tasks = listOf(
            task(
                1, "上周完成", millisOf(2026, 12, 6, 21, 0),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 6, 22, 10),
            ),
            task(
                2, "本周完成但无到期时间", null,
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 8, 10, 0),
            ),
        )

        val stats = TaskStatsCalculator.calculate(tasks, now, zone)

        // 分子是分母的子集：到期不在本周的任务不进入本周完成数
        assertEquals(0, stats.weekCompletedCount)
        assertEquals(0, stats.weekDueCount)
        // 分母为 0 时按 0% 处理，不出现除零或 Infinity
        assertEquals(0, stats.weekCompletionRatePercent)
    }

    @Test
    fun calculate_weekBounds_areMondayMidnightInclusiveToNextMondayExclusive() {
        val tasks = listOf(
            task(
                1, "本周一 00:00 到期", millisOf(2026, 12, 7, 0, 0),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 7, 0, 0),
            ),
            task(
                2, "下周一 00:00 到期", millisOf(2026, 12, 14, 0, 0),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 14, 0, 0),
            ),
            task(
                3, "上周日 23:59 到期", millisOf(2026, 12, 6, 23, 59),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 7, 9, 0),
            ),
            task(
                4, "无到期时间", null,
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 13, 23, 59),
            ),
        )

        val stats = TaskStatsCalculator.calculate(tasks, now, zone)

        // 仅 T1 落在 [本周一 00:00, 下周一 00:00)，且已完成
        assertEquals(1, stats.weekDueCount)
        assertEquals(1, stats.weekCompletedCount)
    }

    @Test
    fun calculate_todayBounds_useLocalCalendarDay() {
        val tasks = listOf(
            task(1, "今天 00:00", millisOf(2026, 12, 9, 0, 0)),
            task(2, "今天 23:59", millisOf(2026, 12, 9, 23, 59)),
            task(3, "昨天 23:59", millisOf(2026, 12, 8, 23, 59)),
            task(4, "明天 00:00", millisOf(2026, 12, 10, 0, 0)),
        )

        val stats = TaskStatsCalculator.calculate(tasks, now, zone)

        assertEquals(2, stats.todayDueCount)
    }

    @Test
    fun calculate_overdue_excludesCompletedAndDueExactlyNow() {
        val tasks = listOf(
            task(1, "已过期的未完成", now - 1),
            task(2, "恰好到点", now),
            task(3, "已完成但过期", now - 60_000, status = TaskStatus.COMPLETED, completedAt = now - 30_000),
            task(4, "进行中且过期", now - 120_000, status = TaskStatus.IN_PROGRESS),
            task(5, "无到期时间", null),
            task(6, "未来到期", now + 60_000),
        )

        val stats = TaskStatsCalculator.calculate(tasks, now, zone)

        assertEquals(2, stats.overdueCount)
    }

    @Test
    fun calculate_weekCompletionRate_roundsToNearestPercent() {
        // 2/3 = 66.67% → 67%
        val completedA = task(
            1, "A", millisOf(2026, 12, 8, 10, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 8, 9, 0),
        )
        val completedB = task(
            2, "B", millisOf(2026, 12, 8, 11, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 8, 10, 0),
        )
        val pendingC = task(3, "C", millisOf(2026, 12, 8, 12, 0))
        assertEquals(
            67,
            TaskStatsCalculator.calculate(listOf(completedA, completedB, pendingC), now, zone)
                .weekCompletionRatePercent,
        )

        // 1/3 = 33.33% → 33%
        assertEquals(
            33,
            TaskStatsCalculator.calculate(listOf(completedA, pendingC, pendingC.copy(id = 4)), now, zone)
                .weekCompletionRatePercent,
        )
    }

    @Test
    fun calculate_manyCompletedThisWeekDueOutsideWeek_rateNeverExceeds100() {
        // 回归用例（用户反馈完成率 900%）：上周及更早到期的遗留任务本周被补完，
        // 这些任务不在本周分母里，也不能进入分子，否则完成率会突破 100%。
        val tasks = listOf(
            task(
                1, "上周到期本周完成", millisOf(2026, 12, 6, 10, 0),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 8, 10, 0),
            ),
            task(
                2, "上上周到期本周完成", millisOf(2026, 12, 1, 10, 0),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 9, 9, 0),
            ),
            task(
                3, "无到期时间本周完成", null,
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 9, 10, 0),
            ),
            task(
                4, "本周到期已完成", millisOf(2026, 12, 9, 18, 0),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 9, 11, 0),
            ),
        )

        val stats = TaskStatsCalculator.calculate(tasks, now, zone)

        assertEquals(1, stats.weekDueCount)
        assertEquals(1, stats.weekCompletedCount)
        assertEquals(100, stats.weekCompletionRatePercent)
    }

    @Test
    fun calculate_weekCompletionRate_neverExceeds100ForAnyStatusMix() {
        // 本周到期的任务全部已完成 → 上限恰为 100%，不会因历史补完而溢出
        val tasks = (1..5).map { id ->
            task(
                id.toLong(), "本周任务 $id", millisOf(2026, 12, 8, 10, 0),
                status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 8, 9, 0),
            )
        } + task(
            99, "陈年逾期任务", millisOf(2026, 11, 20, 10, 0),
            status = TaskStatus.COMPLETED, completedAt = millisOf(2026, 12, 9, 8, 0),
        )

        val stats = TaskStatsCalculator.calculate(tasks, now, zone)

        assertEquals(5, stats.weekDueCount)
        assertEquals(5, stats.weekCompletedCount)
        assertEquals(100, stats.weekCompletionRatePercent)
    }
}
