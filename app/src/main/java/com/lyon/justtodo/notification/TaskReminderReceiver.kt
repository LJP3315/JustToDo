package com.lyon.justtodo.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lyon.justtodo.JustToDoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 系统闹钟到点后触发的接收器（BR-3.6）。
 *
 * 收到广播后先确认任务仍然有效（没被删除、没被完成、没提醒过），
 * 再发系统通知并写一条 remind 历史。数据库操作放到后台线程，
 * 用 goAsync() 保证广播返回后协程仍能跑完。
 */
class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val application = context.applicationContext as? JustToDoApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val task = application.repository.consumeReminder(taskId) ?: return@launch
                if (AppVisibility.isForeground) {
                    // 应用正在前台：弹应用内对话框，不再重复发系统通知。
                    ForegroundReminderBus.show(task)
                } else {
                    // 应用在后台：走系统通知，通知上带「完成」「稍后 10 分钟」按钮。
                    TaskReminderNotifier.show(context, task)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        /** 闹钟 Intent 里携带的任务 id。 */
        const val EXTRA_TASK_ID = "com.lyon.justtodo.extra.TASK_ID"
    }
}
