package com.lyon.justtodo.domain.reminder

/**
 * 提醒时刻计算（纯函数，不读写系统时间与数据库）。
 *
 * 对应需求文档 BR-3.1：
 * - 触发时刻 = 到期时间 − 提醒提前量；
 * - 任务自己的提前量优先，没有时用设置里的默认值；
 * - 算出的时刻已经过去时不再补排提醒，由调用方把任务标记为「已错过」；
 * - 任务没有到期时间时不提醒。
 *
 * 放在 domain 层是为了能脱离 Android 环境直接写单元测试，
 * 后续闹钟调度只依赖这里的计算结果。
 */
object ReminderTime {

    /** 一分钟对应的毫秒数。 */
    private const val MILLIS_PER_MINUTE = 60_000L

    /** 计算结果的三种情况。 */
    sealed interface Result {
        /** 已算出未来要响的时刻（毫秒时间戳）。 */
        data class Scheduled(val triggerAt: Long) : Result

        /** 任务没有到期时间，不需要提醒。 */
        data object NoDueTime : Result

        /** 该响的时刻已经过去，不再补响。 */
        data object Missed : Result
    }

    /**
     * 取实际生效的提醒提前量。
     *
     * @param taskOffsetMin 任务自己的提前量；null 表示跟随设置里的默认值
     * @param defaultOffsetMin 设置里的默认提前量
     */
    fun resolveOffsetMin(taskOffsetMin: Int?, defaultOffsetMin: Int): Int =
        (taskOffsetMin ?: defaultOffsetMin).coerceAtLeast(0)

    /**
     * 计算任务的提醒触发时刻。
     *
     * 触发时刻等于「现在」也按已错过处理：此刻再登记闹钟只会得到一次
     * 延迟的、意义不大的提醒，不如留给用户自己处理。
     *
     * @param dueAt 到期时间（毫秒时间戳），null 表示没有到期时间
     * @param taskOffsetMin 任务自己的提前量，null 表示使用默认值
     * @param defaultOffsetMin 设置里的默认提前量（分钟）
     * @param nowMillis 当前时间（毫秒时间戳），由调用方传入便于测试
     */
    fun compute(
        dueAt: Long?,
        taskOffsetMin: Int?,
        defaultOffsetMin: Int,
        nowMillis: Long,
    ): Result {
        if (dueAt == null) return Result.NoDueTime
        val offsetMin = resolveOffsetMin(taskOffsetMin, defaultOffsetMin)
        val triggerAt = dueAt - offsetMin * MILLIS_PER_MINUTE
        return if (triggerAt <= nowMillis) Result.Missed else Result.Scheduled(triggerAt)
    }
}
