package com.lyon.justtodo.ui.edit

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 日期展示格式：yyyy-MM-dd。 */
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/** 时间展示格式：HH:mm（24 小时制）。 */
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 一天对应的毫秒数，用于 DatePicker 的 UTC 日期换算。 */
private const val MILLIS_PER_DAY = 86_400_000L

/**
 * 新建任务的默认到期时间：最近的 20:00。
 *
 * 今天 20:00 还没到就用今天，否则顺延到明天，避免一打开编辑页
 * 就得到一个「已过期」的默认值（BR-1.2）。
 */
internal fun defaultDueAt(nowMillis: Long): Long {
    val zone = ZoneId.systemDefault()
    val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val todayAt20 = now.toLocalDate().atTime(20, 0).atZone(zone)
    val target = if (todayAt20.toInstant().toEpochMilli() > nowMillis) {
        todayAt20
    } else {
        now.toLocalDate().plusDays(1).atTime(20, 0).atZone(zone)
    }
    return target.toInstant().toEpochMilli()
}

/** 毫秒时间戳 → 设备时区的日期。 */
internal fun millisToLocalDate(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

/** 毫秒时间戳 → 设备时区的时间。 */
internal fun millisToLocalTime(millis: Long): LocalTime =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()

/** 把「日期 + 时:分」按设备时区合成毫秒时间戳。 */
internal fun combineDateAndTime(date: LocalDate, hour: Int, minute: Int): Long =
    date.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** 毫秒时间戳 → yyyy-MM-dd。 */
internal fun formatDate(millis: Long): String = millisToLocalDate(millis).format(DATE_FORMATTER)

/** 毫秒时间戳 → HH:mm。 */
internal fun formatTime(millis: Long): String = millisToLocalTime(millis).format(TIME_FORMATTER)

/**
 * 把 LocalDate 转成 DatePicker 需要的 UTC 毫秒值。
 *
 * Material3 的 DatePicker 内部用 UTC 零点表示日期，直接用系统时区换算
 * 会在东八区出现差一天的问题，所以统一用 epochDay 计算。
 */
internal fun datePickerMillis(date: LocalDate): Long = date.toEpochDay() * MILLIS_PER_DAY

/** DatePicker 返回的 UTC 毫秒值 → LocalDate。 */
internal fun dateFromPickerMillis(millis: Long): LocalDate =
    LocalDate.ofEpochDay(millis / MILLIS_PER_DAY)
