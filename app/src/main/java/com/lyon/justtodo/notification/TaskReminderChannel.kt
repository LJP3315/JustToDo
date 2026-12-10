package com.lyon.justtodo.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.lyon.justtodo.R

/**
 * 任务提醒通知渠道（需求文档 BR-3.4：固定 id `task_reminder`，IMPORTANCE_HIGH）。
 *
 * 渠道要在「发第一条通知」之前创建。这里放在 Application 启动时创建，好处是：
 * 用户授权后第一次提醒不会因为渠道尚未出现而被系统降级或吞掉；
 * 系统设置里也能立刻看到「任务提醒」这一项。
 *
 * 创建渠道本身不需要 POST_NOTIFICATIONS 权限，重复调用也安全（同 id 更新属性）。
 */
object TaskReminderChannel {

    /** 渠道 id，闹钟/通知代码统一引用这个常量。 */
    const val ID = "task_reminder"

    /** 在应用启动时创建或更新提醒渠道。 */
    fun create(context: Context) {
        val channel = NotificationChannel(
            ID,
            context.getString(R.string.notification_channel_task_reminder),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_task_reminder_description)
            enableVibration(true)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }
}
