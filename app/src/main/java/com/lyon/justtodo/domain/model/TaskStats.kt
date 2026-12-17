package com.lyon.justtodo.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * 首页统计结果（T43 / BR-4.5），全部实时计算、不落库。
 *
 * 口径说明（BR-4.5 / 表 6-8 / AC-4.3）：
 * - [todayDueCount] 今日待办：到期时间落在本地「今天」的任务数（含已完成，
 *   今日视图默认折叠已完成，见 BR-4.6）；
 * - [overdueCount] 逾期：未完成且到期时间早于当前时刻的任务数（BR-4.3 派生字段）；
 * - [weekDueCount] 本周到期：到期时间落在本地自然周（周一 00:00 至下周一 00:00）的任务数，
 *   已完成的任务也计入分母；上周逾期任务不属于本周到期；
 * - [weekCompletedCount] 本周到期且已完成的任务数：分子是分母的子集，
 *   保证完成率恒不超过 100%；到期在上周但本周才完成的任务不计入（只算逾期/完成历史）。
 */
data class TaskStats(
    val todayDueCount: Int = 0,
    val overdueCount: Int = 0,
    val weekCompletedCount: Int = 0,
    val weekDueCount: Int = 0,
) {
    /** 本周完成率（百分比整数）；分母为 0 时按 0% 处理。 */
    val weekCompletionRatePercent: Int
        get() = if (weekDueCount == 0) {
            0
        } else {
            (weekCompletedCount * 100.0 / weekDueCount).roundToInt()
        }
}

/**
 * 统计口径计算器（纯函数，便于单测）。
 *
 * 数据库里没有统计表，每次任务变化或时间刷新时用当前任务列表直接算。
 */
object TaskStatsCalculator {

    fun calculate(
        tasks: List<Task>,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): TaskStats {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(7)
        val weekStartMillis = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val weekEndMillis = weekEnd.atStartOfDay(zone).toInstant().toEpochMilli()

        var todayDue = 0
        var overdue = 0
        var weekDue = 0
        var weekCompleted = 0

        for (task in tasks) {
            val dueAt = task.dueAt
            if (dueAt != null) {
                val dueDate = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
                if (dueDate == today) todayDue++
                if (dueAt >= weekStartMillis && dueAt < weekEndMillis) {
                    weekDue++
                    // 分子取分母的子集：本周到期且已完成，完成率恒 ≤ 100%
                    if (task.status == TaskStatus.COMPLETED) weekCompleted++
                }
                if (task.status != TaskStatus.COMPLETED && dueAt < nowMillis) overdue++
            }
        }

        return TaskStats(
            todayDueCount = todayDue,
            overdueCount = overdue,
            weekCompletedCount = weekCompleted,
            weekDueCount = weekDue,
        )
    }
}
