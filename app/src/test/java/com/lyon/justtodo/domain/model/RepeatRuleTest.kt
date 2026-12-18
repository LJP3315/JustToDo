package com.lyon.justtodo.domain.model

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 重复规则的纯函数测试：序列化、解析与下一次到期时刻计算（EF-1 / BR-5.1～5.2）。
 *
 * 时间断言使用 Asia/Shanghai 时区，与其它时间相关测试保持一致。
 */
class RepeatRuleTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun dateOf(millis: Long): LocalDateTime =
        LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), zone)

    @Test
    fun daily_nextOccurrence_isNextDaySameTime() {
        val rule = RepeatRule.parse("FREQ=DAILY")!!
        val next = rule.nextOccurrence(millis(2026, 12, 17, 8, 0), zone)!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 8, 0), dateOf(next))
    }

    @Test
    fun dailyWithInterval_skipsSpecifiedDays() {
        val rule = RepeatRule.parse("FREQ=DAILY;INTERVAL=3")!!
        val next = rule.nextOccurrence(millis(2026, 12, 17, 8, 0), zone)!!
        assertEquals(LocalDateTime.of(2026, 12, 20, 8, 0), dateOf(next))
    }

    /** AC-5.2：每周一、周三的任务只在周一、周三生成。 */
    @Test
    fun weekly_mondayWednesday_onlyLandsOnThoseDays() {
        val rule = RepeatRule.parse("FREQ=WEEKLY;BYDAY=MO,WE")!!
        // 2026-12-17 是周四，下一次应是下周一（12-21）
        val first = rule.nextOccurrence(millis(2026, 12, 17, 9, 0), zone)!!
        assertEquals(LocalDateTime.of(2026, 12, 21, 9, 0), dateOf(first))
        val second = rule.nextOccurrence(first, zone)!!
        assertEquals(LocalDateTime.of(2026, 12, 23, 9, 0), dateOf(second))
        val third = rule.nextOccurrence(second, zone)!!
        assertEquals(LocalDateTime.of(2026, 12, 28, 9, 0), dateOf(third))
    }

    /** AC-5.3：每月 31 日的任务在 2 月顺延到 2 月最后一天（BR-5.2）。 */
    @Test
    fun monthly31_inFebruary_clampsToLastDay() {
        val rule = RepeatRule.parse("FREQ=MONTHLY;BYMONTHDAY=31")!!
        // 2027-01-31 → 2027-02-28（2027 不是闰年）
        val feb = rule.nextOccurrence(millis(2027, 1, 31, 8, 0), zone)!!
        assertEquals(LocalDateTime.of(2027, 2, 28, 8, 0), dateOf(feb))
        // 2028-01-31 → 2028-02-29（闰年）
        val leapFeb = rule.nextOccurrence(millis(2028, 1, 31, 8, 0), zone)!!
        assertEquals(LocalDateTime.of(2028, 2, 29, 8, 0), dateOf(leapFeb))
        // 2 月顺延后，3 月恢复 31 日
        val march = rule.nextOccurrence(feb, zone)!!
        assertEquals(LocalDateTime.of(2027, 3, 31, 8, 0), dateOf(march))
    }

    @Test
    fun monthly30_inFebruary_clampsToLastDay() {
        val rule = RepeatRule.parse("FREQ=MONTHLY;BYMONTHDAY=30")!!
        val feb = rule.nextOccurrence(millis(2027, 1, 30, 8, 0), zone)!!
        assertEquals(LocalDateTime.of(2027, 2, 28, 8, 0), dateOf(feb))
    }

    @Test
    fun parse_roundTripsSerializedRules() {
        val daily = RepeatRule(RepeatRule.Frequency.DAILY)
        assertEquals("FREQ=DAILY", daily.serialize())
        assertEquals(daily, RepeatRule.parse(daily.serialize()))

        val every3 = RepeatRule(RepeatRule.Frequency.DAILY, interval = 3)
        assertEquals("FREQ=DAILY;INTERVAL=3", every3.serialize())
        assertEquals(every3, RepeatRule.parse(every3.serialize()))

        val weekly = RepeatRule(
            RepeatRule.Frequency.WEEKLY,
            weekdays = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY),
        )
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE", weekly.serialize())
        assertEquals(weekly, RepeatRule.parse(weekly.serialize()))

        val monthly = RepeatRule(RepeatRule.Frequency.MONTHLY, monthDay = 15)
        assertEquals("FREQ=MONTHLY;BYMONTHDAY=15", monthly.serialize())
        assertEquals(monthly, RepeatRule.parse(monthly.serialize()))
    }

    @Test
    fun parse_invalidRules_returnsNull() {
        assertNull(RepeatRule.parse(null))
        assertNull(RepeatRule.parse(""))
        assertNull(RepeatRule.parse("FREQ=YEARLY"))
        assertNull(RepeatRule.parse("FREQ=WEEKLY"))
        assertNull(RepeatRule.parse("FREQ=MONTHLY;BYMONTHDAY=32"))
        assertNull(RepeatRule.parse("FREQ=MONTHLY"))
        assertNull(RepeatRule.parse("garbage"))
    }

    @Test
    fun describe_returnsChineseText() {
        assertEquals("每天", RepeatRule(RepeatRule.Frequency.DAILY).describe())
        assertEquals("每 3 天", RepeatRule(RepeatRule.Frequency.DAILY, interval = 3).describe())
        assertEquals(
            "每周一、周三",
            RepeatRule(
                RepeatRule.Frequency.WEEKLY,
                weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            ).describe(),
        )
        assertEquals(
            "每月 15 日",
            RepeatRule(RepeatRule.Frequency.MONTHLY, monthDay = 15).describe(),
        )
    }
}
