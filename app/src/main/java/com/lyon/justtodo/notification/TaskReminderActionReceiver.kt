package com.lyon.justtodo.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.lyon.justtodo.JustToDoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 处理系统通知上的操作按钮（AC-3.7）。
 *
 * - 「完成」：把任务标记为已完成并取消后续提醒；
 * - 「稍后 10 分钟」：10 分钟后再次提醒，并写一条 snooze 历史。
 *
 * 处理完统一收起通知，避免用户重复点击。
 */
class TaskReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TaskReminderReceiver.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val application = context.applicationContext as? JustToDoApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_COMPLETE -> application.repository.completeTask(taskId)
                    ACTION_SNOOZE -> application.repository.snoozeTask(taskId)
                }
                // 无论任务当前是否有效，都把这条通知收起来。
                NotificationManagerCompat.from(context).cancel(taskId.toInt())
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE = "com.lyon.justtodo.action.COMPLETE"
        const val ACTION_SNOOZE = "com.lyon.justtodo.action.SNOOZE"
    }
}
