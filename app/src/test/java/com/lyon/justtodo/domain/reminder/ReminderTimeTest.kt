package com.lyon.justtodo.domain.reminder

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 提醒时刻计算的单元测试。
 *
 * 全部使用固定毫秒值，不依赖设备时区与真实时间，任何机器上结果一致。
 */
class ReminderTimeTest {

    private val now = 1_000_000_000_000L
    private val minute = 60_000L

    @Test
    fun compute_withoutDueTime_returnsNoDueTime() {
        assertEquals(
            ReminderTime.Result.NoDueTime,
            ReminderTime.compute(
                dueAt = null,
                taskOffsetMin = 10,
                defaultOffsetMin = 10,
                nowMillis = now,
            ),
        )
    }

    @Test
    fun compute_taskOffsetOverridesDefault() {
        val dueAt = now + 60 * minute

        val result = ReminderTime.compute(
            dueAt = dueAt,
            taskOffsetMin = 5,
            defaultOffsetMin = 30,
            nowMillis = now,
        )

        assertEquals(ReminderTime.Result.Scheduled(dueAt - 5 * minute), result)
    }

    @Test
    fun compute_nullTaskOffsetUsesDefault() {
        val dueAt = now + 60 * minute

        val result = ReminderTime.compute(
            dueAt = dueAt,
            taskOffsetMin = null,
            defaultOffsetMin = 10,
            nowMillis = now,
        )

        assertEquals(ReminderTime.Result.Scheduled(dueAt - 10 * minute), result)
    }

    @Test
    fun compute_zeroOffset_firesAtDueTime() {
        val dueAt = now + 30 * minute

        val result = ReminderTime.compute(
            dueAt = dueAt,
            taskOffsetMin = 0,
            defaultOffsetMin = 10,
            nowMillis = now,
        )

        assertEquals(ReminderTime.Result.Scheduled(dueAt), result)
    }

    @Test
    fun compute_triggerAlreadyPassed_returnsMissed() {
        // 到期时间还有 5 分钟，但提前 10 分钟意味着该在 5 分钟前提醒
        val dueAt = now + 5 * minute

        val result = ReminderTime.compute(
            dueAt = dueAt,
            taskOffsetMin = 10,
            defaultOffsetMin = 0,
            nowMillis = now,
        )

        assertEquals(ReminderTime.Result.Missed, result)
    }

    @Test
    fun compute_triggerExactlyNow_returnsMissed() {
        val dueAt = now + 10 * minute

        val result = ReminderTime.compute(
            dueAt = dueAt,
            taskOffsetMin = 10,
            defaultOffsetMin = 0,
            nowMillis = now,
        )

        assertEquals(ReminderTime.Result.Missed, result)
    }

    @Test
    fun resolveOffsetMin_negativeOffsetTreatedAsZero() {
        assertEquals(0, ReminderTime.resolveOffsetMin(taskOffsetMin = -5, defaultOffsetMin = 10))
    }
}
