package com.lyon.justtodo.notification

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lyon.justtodo.MainActivity
import com.lyon.justtodo.R
import com.lyon.justtodo.domain.model.Task
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 构建并展示「任务到期」通知。
 *
 * 通知内容按需求文档 FR-3 的界面要点：标题是任务名，正文包含到期时间；
 * 点击通知打开应用并定位到对应任务（详情页完成前先进入编辑页）。
 */
object TaskReminderNotifier {

    /** 通知正文里的到期时间格式。 */
    private val dueFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    @SuppressLint("MissingPermission")
    fun show(context: Context, task: Task) {
        // 通知权限被拒时静默跳过，避免 SecurityException；首页已有常驻提示条。
        if (!NotificationPermission.isGranted(context)) return

        val contentIntent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TASK_ID, task.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            task.id.toInt(),
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, TaskReminderChannel.ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(
                context.getString(R.string.notification_task_due, formatDue(task.dueAt))
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(task.id.toInt(), notification)
    }

    /** 毫秒时间戳 → 「MM-dd HH:mm」；没有到期时间时返回空串。 */
    private fun formatDue(dueAt: Long?): String = dueAt?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(dueFormatter)
    }.orEmpty()
}
