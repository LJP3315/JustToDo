package com.lyon.justtodo.ui.edit

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 编辑页日期时间换算的纯函数测试。
 *
 * 所有期望值都用同一个系统时区计算，因此测试在东八区或其他时区都能通过。
 */
class TaskDateTimeTest {

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun millisAt(date: LocalDate, hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun defaultDueAt_beforeEightPm_usesTodayAtEight() {
        val today = LocalDate.of(2026, 12, 13)

        assertEquals(millisAt(today, 20, 0), defaultDueAt(millisAt(today, 10, 0)))
    }

    @Test
    fun defaultDueAt_afterEightPm_usesTomorrowAtEight() {
        val today = LocalDate.of(2026, 12, 13)

        assertEquals(
            millisAt(today.plusDays(1), 20, 0),
            defaultDueAt(millisAt(today, 21, 0)),
        )
    }

    @Test
    fun combineDateAndTime_formatsBackToSameValues() {
        val millis = combineDateAndTime(LocalDate.of(2026, 12, 13), 8, 5)

        assertEquals("2026-12-13", formatDate(millis))
        assertEquals("08:05", formatTime(millis))
    }

    @Test
    fun datePickerConversion_roundTripsWithoutTimeZoneShift() {
        val date = LocalDate.of(2026, 12, 13)

        assertEquals(date, dateFromPickerMillis(datePickerMillis(date)))
    }
}
