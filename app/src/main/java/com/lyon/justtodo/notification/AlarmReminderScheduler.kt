package com.lyon.justtodo.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.reminder.ReminderScheduler
import com.lyon.justtodo.domain.reminder.ReminderTime

/**
 * 用系统闹钟实现的任务提醒调度器。
 *
 * 对应需求文档 BR-3.2 / BR-3.3：
 * - 每条任务只保留一个待触发闹钟，用任务 id 作为 PendingIntent 的 requestCode，
 *   Intent 的 data 也带上任务 id，双重保证不同任务互不覆盖；
 * - 已授权精确闹钟时用 setExactAndAllowWhileIdle，未授权时降级为不精确闹钟，
 *   保证功能仍可用，只是可能延迟。
 */
class AlarmReminderScheduler(context: Context) : ReminderScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    override fun schedule(task: Task, defaultOffsetMin: Int): ReminderTime.Result {
        // 改时间、改状态、重复保存都可能再次调用，先清掉旧闹钟（BR-3.2）。
        cancel(task.id)

        val result = ReminderTime.compute(
            dueAt = task.dueAt,
            taskOffsetMin = task.remindOffsetMin,
            defaultOffsetMin = defaultOffsetMin,
            nowMillis = System.currentTimeMillis(),
        )
        if (result is ReminderTime.Result.Scheduled) {
            setAlarm(result.triggerAt, pendingIntent(task.id))
        }
        return result
    }

    override fun scheduleAt(taskId: Long, triggerAt: Long) {
        cancel(taskId)
        setAlarm(triggerAt, pendingIntent(taskId))
    }

    /** 按是否拥有精确闹钟权限选择精确或降级闹钟。 */
    private fun setAlarm(triggerAt: Long, pendingIntent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !alarmManager.canScheduleExactAlarms()
        ) {
            // 没有精确闹钟权限时降级：仍会响，但系统可能为了省电推迟几分钟。
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent,
            )
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent,
            )
        }
    }

    override fun cancel(taskId: Long) {
        // FLAG_NO_CREATE：没有登记过就什么也不做，不产生多余的 PendingIntent。
        val existing = PendingIntent.getBroadcast(
            appContext,
            taskId.toInt(),
            receiverIntent(taskId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(existing)
        existing.cancel()
    }

    /** 构造触发时交给接收器的 PendingIntent。 */
    private fun pendingIntent(taskId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            taskId.toInt(),
            receiverIntent(taskId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * 接收器 Intent。
     *
     * data 用任务 id 唯一化，避免同一 requestCode 下不同任务的 Intent 被系统合并；
     * extra 里再带一份 id，接收器读取更直观。
     */
    private fun receiverIntent(taskId: Long): Intent =
        Intent(appContext, TaskReminderReceiver::class.java)
            .setData(Uri.parse("justtodo://reminder/$taskId"))
            .putExtra(TaskReminderReceiver.EXTRA_TASK_ID, taskId)
}
