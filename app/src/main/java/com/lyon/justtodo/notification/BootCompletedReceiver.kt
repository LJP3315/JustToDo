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
 * 开机广播接收器（BR-3.7）。
 *
 * 设备重启后系统会清空所有闹钟，这里在开机完成时重新登记未来 48 小时内的提醒。
 * 应用每次冷启动也会做同样的巡检，两者互为兜底。
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val application = context.applicationContext as? JustToDoApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                application.repository.rescheduleUpcomingReminders()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
