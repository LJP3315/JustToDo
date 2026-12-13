package com.lyon.justtodo.domain.reminder

import com.lyon.justtodo.domain.model.Task

/**
 * 任务提醒的登记入口。
 *
 * domain 层只定义「要做什么」，真正调用系统闹钟的实现放在 notification 包，
 * 这样数据层和测试代码都不需要依赖 Android 系统服务。
 */
interface ReminderScheduler {

    /**
     * 按任务最新的到期时间登记提醒。
     *
     * 实现必须先取消该任务已有的提醒再重新登记（BR-3.2），
     * 避免改时间后旧闹钟仍然生效。
     *
     * @return 计算结果，调用方可据此把「已错过」写回数据库
     */
    fun schedule(task: Task, defaultOffsetMin: Int): ReminderTime.Result

    /**
     * 在指定时刻直接登记一次提醒，用于「稍后 10 分钟」。
     *
     * 同样会先取消该任务已有的提醒，保证一条任务只留一个待触发闹钟。
     */
    fun scheduleAt(taskId: Long, triggerAt: Long)

    /** 取消该任务所有待触发的提醒。 */
    fun cancel(taskId: Long)
}
