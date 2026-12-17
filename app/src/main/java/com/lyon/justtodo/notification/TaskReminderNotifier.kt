package com.lyon.justtodo.notification

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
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

        val dueText = context.getString(R.string.notification_task_due, formatDue(task.dueAt))
        val priorityText = context.getString(
            R.string.notification_task_priority,
            priorityLabel(task.priority),
        )

        val notification = NotificationCompat.Builder(context, TaskReminderChannel.ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText("$dueText · $priorityText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            // 通知上的快捷操作：完成 / 稍后 10 分钟（AC-3.7）。
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.notification_action_complete),
                actionPendingIntent(context, task.id, TaskReminderActionReceiver.ACTION_COMPLETE),
            )
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.notification_action_snooze),
                actionPendingIntent(context, task.id, TaskReminderActionReceiver.ACTION_SNOOZE),
            )
            .build()

        NotificationManagerCompat.from(context).notify(task.id.toInt(), notification)
    }

    /**
     * 通知按钮的 PendingIntent。
     *
     * action 与 data 都不同，即使 requestCode 相同，系统也会把它们当成不同的 Intent。
     */
    private fun actionPendingIntent(
        context: Context,
        taskId: Long,
        action: String,
    ): PendingIntent {
        val intent = Intent(context, TaskReminderActionReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("justtodo://reminder/$taskId/$action"))
            .putExtra(TaskReminderReceiver.EXTRA_TASK_ID, taskId)
        return PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 毫秒时间戳 → 「MM-dd HH:mm」；没有到期时间时返回空串。 */
    private fun formatDue(dueAt: Long?): String = dueAt?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(dueFormatter)
    }.orEmpty()

    /** 优先级文字（T30：通知正文同时给出到期时间与优先级）。 */
    private fun priorityLabel(priority: Int): String = when (priority) {
        Task.PRIORITY_LOW -> "低"
        Task.PRIORITY_HIGH -> "高"
        else -> "中"
    }
}
