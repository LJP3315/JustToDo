package com.lyon.justtodo.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 列表项到期文案与逾期判断的纯函数测试。
 *
 * 固定时区与「现在」，避免测试结果随运行机器的时区和日期变化。
 */
class TaskDueTextTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val now: Long = millisOf(2026, 12, 13, 12, 0)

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

    @Test
    fun formatDueText_today_showsRelativeDayAndTime() {
        val dueAt = millisOf(2026, 12, 13, 20, 30)

        assertEquals("今天 20:30", formatDueText(dueAt, now, zone))
    }

    @Test
    fun formatDueText_tomorrow_showsRelativeDayAndTime() {
        val dueAt = millisOf(2026, 12, 14, 9, 5)

        assertEquals("明天 09:05", formatDueText(dueAt, now, zone))
    }

    @Test
    fun formatDueText_yesterday_showsRelativeDayAndTime() {
        val dueAt = millisOf(2026, 12, 12, 8, 0)

        assertEquals("昨天 08:00", formatDueText(dueAt, now, zone))
    }

    @Test
    fun formatDueText_sameYear_showsMonthDayAndTime() {
        val dueAt = millisOf(2026, 3, 5, 7, 0)

        assertEquals("03-05 07:00", formatDueText(dueAt, now, zone))
    }

    @Test
    fun formatDueText_otherYear_showsFullDateAndTime() {
        val dueAt = millisOf(2027, 1, 2, 18, 0)

        assertEquals("2027-01-02 18:00", formatDueText(dueAt, now, zone))
    }

    @Test
    fun isOverdue_trueOnlyForIncompleteTaskWithPastDue() {
        val past = millisOf(2026, 12, 13, 11, 0)
        val future = millisOf(2026, 12, 13, 13, 0)

        assertTrue(isOverdue(isCompleted = false, dueAt = past, nowMillis = now))
        assertFalse(isOverdue(isCompleted = true, dueAt = past, nowMillis = now))
        assertFalse(isOverdue(isCompleted = false, dueAt = future, nowMillis = now))
        assertFalse(isOverdue(isCompleted = false, dueAt = null, nowMillis = now))
    }
}
