package com.lyon.justtodo.notification

/**
 * 记录应用是否正在前台显示。
 *
 * 提醒触发时需要区分两种展示方式（BR-3.6）：
 * - 前台：弹应用内对话框；
 * - 后台：发系统通知。
 *
 * 本项目只有一个 Activity，由 [com.lyon.justtodo.MainActivity] 在 onStart/onStop 时更新即可。
 */
object AppVisibility {

    @Volatile
    var isForeground: Boolean = false
        private set

    fun onStart() {
        isForeground = true
    }

    fun onStop() {
        isForeground = false
    }
}
