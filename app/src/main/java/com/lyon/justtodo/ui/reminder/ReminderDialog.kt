package com.lyon.justtodo.ui.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 弹窗里的到期时间格式。 */
private val DUE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/**
 * 应用在前台时的任务提醒弹窗（FR-3 / AC-3.2）。
 *
 * 三个动作与需求文档一致：「完成」「稍后 10 分钟」「查看」；
 * 点弹窗外部或返回键等同于「知道了」，不会再次提醒。
 */
@Composable
fun ReminderDialog(
    task: Task,
    onComplete: () -> Unit,
    onSnooze: () -> Unit,
    onView: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "任务提醒",
                    color = Indigo,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = task.title,
                    color = TextMain,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "到期时间：${formatDue(task.dueAt)}",
                    color = TextSub,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onSnooze) {
                        Text("稍后 10 分钟")
                    }
                    TextButton(onClick = onView) {
                        Text("查看")
                    }
                    TextButton(onClick = onComplete) {
                        Text(
                            text = "完成",
                            color = Indigo,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/** 毫秒时间戳 → 「MM-dd HH:mm」；没有到期时间时显示「未设置」。 */
private fun formatDue(dueAt: Long?): String = dueAt?.let {
    Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DUE_FORMATTER)
} ?: "未设置"
