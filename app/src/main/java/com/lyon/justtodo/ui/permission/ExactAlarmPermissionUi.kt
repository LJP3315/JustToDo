package com.lyon.justtodo.ui.permission

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

/** 说明弹层的图标颜色，与通知提示条保持同一套暖橙色。 */
private val HintIcon = Color(0xFFD97706)

/**
 * 首次进入时的「闹钟和提醒」权限说明弹层。
 *
 * Android 不允许 App 直接弹出这个权限的系统授权框，所以「去开启」只能跳转系统设置；
 * 用户点「暂不」也能继续使用，只是提醒可能被系统推迟几分钟（BR-3.3 / AC-3.8）。
 */
@Composable
fun ExactAlarmPermissionDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = HintIcon,
            )
        },
        title = { Text("让提醒更准时") },
        text = {
            Text(
                "Android 12 起，系统可能为了省电把提醒推迟几分钟。\n\n" +
                    "开启「闹钟和提醒」权限后，JustToDo 会在你设定的时间准时提醒；" +
                    "不开启也能正常使用，只是提醒可能晚几分钟。"
            )
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings) {
                Text("去开启", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("暂不")
            }
        },
    )
}
