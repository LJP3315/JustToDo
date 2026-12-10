package com.lyon.justtodo.notification

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 系统通知权限的读取与跳转入口。
 *
 * 「能不能发通知」由两层状态共同决定：
 * 1. 运行时权限 POST_NOTIFICATIONS 是否授予：仅 Android 13（API 33）及以上存在；
 * 2. 系统通知总开关 [NotificationManagerCompat.areNotificationsEnabled] 是否打开：
 *    所有版本都存在，用户在系统设置里关掉后同样发不出通知。
 *
 * 两者任一不满足都视为「通知不可用」，界面据此显示提示条；
 * 读取逻辑集中在这里，ViewModel 不直接依赖 Android 通知 API，方便替换与测试。
 */
object NotificationPermission {

    /** Android 13 起需要运行时申请的权限（低版本上引用该常量只是字符串，没有副作用）。 */
    const val POST_NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS

    /** 当前应用能否真正展示系统通知。 */
    fun isGranted(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * 打开本应用的「通知」系统设置页，用户可在这里重新允许通知。
     *
     * 使用 ACTION_APP_NOTIFICATION_SETTINGS 而不是应用详情页，少一步跳转；
     * 加 NEW_TASK 是因为调用方可能不是 Activity（例如以后从 Application 层调用）。
     */
    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
