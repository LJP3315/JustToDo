package com.lyon.justtodo.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * 定期任务的重复规则（EF-1），以简化 RRULE 字符串保存（BR-5.1）。
 *
 * 支持三种频率：
 * - 每天／每 N 天：`FREQ=DAILY`、`FREQ=DAILY;INTERVAL=3`；
 * - 每周指定星期几：`FREQ=WEEKLY;BYDAY=MO,WE`；
 * - 每月指定日期：`FREQ=MONTHLY;BYMONTHDAY=15`。
 *
 * 规则只描述「下一次是哪天」，时刻由当前实例的到期时间继承；
 * 每月 29／30／31 日在短月份顺延到当月最后一天（BR-5.2）。
 *
 * @property frequency 重复频率
 * @property interval 间隔；仅「每 N 天」使用，其余频率固定为 1
 * @property weekdays 每周重复时的星期集合，按周一～周日排序
 * @property monthDay 每月重复时的日期（1～31）
 */
data class RepeatRule(
    val frequency: Frequency,
    val interval: Int = 1,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val monthDay: Int? = null,
) {

    /** 重复频率。 */
    enum class Frequency { DAILY, WEEKLY, MONTHLY }

    init {
        require(interval >= 1) { "interval must be >= 1" }
        require(monthDay == null || monthDay in 1..31) { "monthDay must be in 1..31" }
    }

    /** 序列化为数据库里的简化 RRULE 字符串。 */
    fun serialize(): String = when (frequency) {
        Frequency.DAILY ->
            if (interval == 1) "FREQ=DAILY" else "FREQ=DAILY;INTERVAL=$interval"

        Frequency.WEEKLY -> "FREQ=WEEKLY;BYDAY=" +
            weekdays.sortedBy { it.value }.joinToString(",") { weekdayCode(it) }

        Frequency.MONTHLY -> "FREQ=MONTHLY;BYMONTHDAY=${monthDay ?: 1}"
    }

    /** 中文描述，如「每天」「每周一、周三」「每月 15 日」。 */
    fun describe(): String = when (frequency) {
        Frequency.DAILY -> if (interval == 1) "每天" else "每 $interval 天"
        Frequency.WEEKLY -> {
            val labels = weekdays.sortedBy { it.value }.joinToString("、") { "周${weekdayLabel(it)}" }
            if (labels.isEmpty()) "每周" else "每$labels"
        }

        Frequency.MONTHLY -> "每月 ${monthDay ?: 1} 日"
    }

    /**
     * 计算当前实例之后的下一次到期时刻。
     *
     * @param dueAt 当前实例的到期时间（毫秒时间戳）
     * @param zone 计算使用的时区
     * @return 下一次到期时间；规则不完整（如每周未选星期）时返回 null
     */
    fun nextOccurrence(dueAt: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val base = Instant.ofEpochMilli(dueAt).atZone(zone)
        return when (frequency) {
            Frequency.DAILY -> base.plusDays(interval.toLong()).toInstant().toEpochMilli()

            Frequency.WEEKLY -> {
                if (weekdays.isEmpty()) return null
                var date = base.toLocalDate().plusDays(1)
                // 最多向后找 7 天，一定能命中选中的星期
                while (date.dayOfWeek !in weekdays) {
                    date = date.plusDays(1)
                }
                date.atTime(base.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
            }

            Frequency.MONTHLY -> {
                val target = YearMonth.from(base).plusMonths(1)
                // BR-5.2：短月份顺延到最后一天，不跳过、不报错
                val day = (monthDay ?: base.dayOfMonth).coerceIn(1, target.lengthOfMonth())
                target.atDay(day).atTime(base.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
            }
        }
    }

    companion object {
        /** 「每 N 天」允许的最大间隔。 */
        const val MAX_INTERVAL = 30

        /**
         * 解析数据库里的简化 RRULE。
         *
         * @return 规则对象；null／空串／无法识别时返回 null
         */
        fun parse(raw: String?): RepeatRule? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            val params = text.uppercase()
                .split(';')
                .mapNotNull { part ->
                    val index = part.indexOf('=')
                    if (index <= 0) null else part.substring(0, index) to part.substring(index + 1)
                }
                .toMap()
            return when (params["FREQ"]) {
                "DAILY" -> RepeatRule(
                    frequency = Frequency.DAILY,
                    interval = params["INTERVAL"]?.toIntOrNull()
                        ?.coerceIn(1, MAX_INTERVAL) ?: 1,
                )

                "WEEKLY" -> {
                    val days = params["BYDAY"]?.split(',')
                        ?.mapNotNull(::parseWeekday)
                        ?.toSet()
                        .orEmpty()
                    if (days.isEmpty()) null else RepeatRule(
                        frequency = Frequency.WEEKLY,
                        weekdays = days,
                    )
                }

                "MONTHLY" -> {
                    val day = params["BYMONTHDAY"]?.toIntOrNull() ?: return null
                    if (day !in 1..31) null else RepeatRule(
                        frequency = Frequency.MONTHLY,
                        monthDay = day,
                    )
                }

                else -> null
            }
        }

        /** 中文星期标签：一～日。 */
        fun weekdayLabel(day: DayOfWeek): String = WEEKDAY_LABELS[day.value - 1]

        /** 所有星期，按周一～周日排列。 */
        val ALL_WEEKDAYS: List<DayOfWeek> = DayOfWeek.entries

        private val WEEKDAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

        private fun weekdayCode(day: DayOfWeek): String = when (day) {
            DayOfWeek.MONDAY -> "MO"
            DayOfWeek.TUESDAY -> "TU"
            DayOfWeek.WEDNESDAY -> "WE"
            DayOfWeek.THURSDAY -> "TH"
            DayOfWeek.FRIDAY -> "FR"
            DayOfWeek.SATURDAY -> "SA"
            DayOfWeek.SUNDAY -> "SU"
        }

        private fun parseWeekday(code: String): DayOfWeek? = when (code.trim()) {
            "MO" -> DayOfWeek.MONDAY
            "TU" -> DayOfWeek.TUESDAY
            "WE" -> DayOfWeek.WEDNESDAY
            "TH" -> DayOfWeek.THURSDAY
            "FR" -> DayOfWeek.FRIDAY
            "SA" -> DayOfWeek.SATURDAY
            "SU" -> DayOfWeek.SUNDAY
            else -> null
        }
    }
}
