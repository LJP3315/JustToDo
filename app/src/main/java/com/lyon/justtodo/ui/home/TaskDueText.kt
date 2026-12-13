package com.lyon.justtodo.ui.home

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 时间展示格式：HH:mm。 */
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 同一年内的日期展示格式：MM-dd。 */
private val MONTH_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")

/** 跨年时的完整日期格式：yyyy-MM-dd。 */
private val FULL_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/**
 * 列表项的到期时间文案。
 *
 * 今天／明天／昨天用相对说法，同年其他日期用 MM-dd，跨年才显示完整日期，
 * 让列表里最重要的信息一眼可读。
 *
 * @param zone 测试时显式传入，生产环境用设备时区
 */
internal fun formatDueText(
    dueAt: Long,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val due = Instant.ofEpochMilli(dueAt).atZone(zone)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val dueDate = due.toLocalDate()
    val time = due.format(TIME_FORMATTER)
    return when {
        dueDate == today -> "今天 $time"
        dueDate == today.plusDays(1) -> "明天 $time"
        dueDate == today.minusDays(1) -> "昨天 $time"
        dueDate.year == today.year -> "${due.format(MONTH_DAY_FORMATTER)} $time"
        else -> "${due.format(FULL_DATE_FORMATTER)} $time"
    }
}

/**
 * 是否逾期：未完成且到期时间早于当前时间。
 *
 * 已完成的任务不再显示「已逾期」，避免完成后还被标红。
 */
internal fun isOverdue(
    isCompleted: Boolean,
    dueAt: Long?,
    nowMillis: Long,
): Boolean = !isCompleted && dueAt != null && dueAt < nowMillis
