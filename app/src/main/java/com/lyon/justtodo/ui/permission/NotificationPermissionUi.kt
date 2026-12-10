package com.lyon.justtodo.ui.permission

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 提示条配色：暖橙色，与首页的紫蓝主色区分开，表示「需要注意但可继续使用」。 */
private val BannerContainer = Color(0xFFFFF2E2)
private val BannerIcon = Color(0xFFD97706)
private val BannerText = Color(0xFF8A4B12)

/**
 * 首页常驻提示条：通知不可用时显示，点击「去设置」跳到系统通知设置页。
 *
 * 需求对应 BR-3.8 / AC-3.6：用户拒绝通知权限或手动关闭后，应用要给出可恢复的入口，
 * 但不能反复弹系统授权框。
 */
@Composable
fun NotificationPermissionBanner(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = BannerContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = BannerIcon,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "通知已关闭，待办到期时可能收不到提醒",
                color = BannerText,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenSettings) {
                Text(
                    text = "去设置",
                    color = Color(0xFFB45309),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/**
 * 首次进入时的通知权限说明弹层。
 *
 * 先解释「为什么要通知」，用户点「开启通知」后才拉起系统授权框：
 * 直接弹系统框容易被用户条件反射拒绝，而且拒绝后系统不会再给第二次机会（Android 13+）。
 * 「暂不」只收起弹层，首页仍保留提示条，后续可一键去系统设置打开。
 */
@Composable
fun NotificationPermissionDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = BannerIcon,
            )
        },
        title = { Text("开启任务提醒") },
        text = {
            Text("开启通知后，待办到期时才能收到系统提醒。我们只用它提醒你的待办，不会发送其他内容。")
        },
        confirmButton = {
            TextButton(onClick = onAllow) {
                Text("开启通知", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("暂不")
            }
        },
    )
}
