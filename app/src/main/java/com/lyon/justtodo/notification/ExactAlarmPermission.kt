package com.lyon.justtodo.notification

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * 「闹钟和提醒」特殊权限的读取与跳转入口。
 *
 * Android 12（API 31）起，精确闹钟需要用户在系统设置里手动开启；
 * Android 11 及以下没有这个开关，[canScheduleExactAlarms] 直接视为已授权。
 */
object ExactAlarmPermission {

    /** 当前系统是否存在这个权限开关。 */
    fun isRequired(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** 当前应用是否被允许使用精确闹钟。 */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    /**
     * 打开系统设置里的「闹钟和提醒」开关页面。
     *
     * 部分厂商 ROM 没有这个页面，跳转失败时退回应用详情页，保证用户仍能找到入口。
     */
    fun openSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        val packageUri = Uri.parse("package:${context.packageName}")
        val requestIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(packageUri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(requestIntent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(packageUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
