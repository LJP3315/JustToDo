package com.lyon.justtodo.domain.notification

/**
 * 精确闹钟（系统里叫「闹钟和提醒」）权限的纯策略。
 *
 * Android 12（API 31）起，App 需要在系统设置里获得该权限才能使用
 * setExactAndAllowWhileIdle 准时提醒；没有权限时只能降级为不精确闹钟。
 *
 * 与通知权限不同，这个权限没有运行时授权框，App 只能跳转系统设置，
 * 因此这里的策略只决定「首次进入时要不要弹说明并引导一次」。
 */
object ExactAlarmPermissionPolicy {

    /** 精确闹钟权限从 Android 12（API 31）开始存在。 */
    const val EXACT_ALARM_SDK = 31

    /** 当前系统是否存在这个权限开关。 */
    fun requiresPermission(sdkInt: Int): Boolean = sdkInt >= EXACT_ALARM_SDK

    /**
     * 首次进入时是否应引导用户开启精确闹钟。
     *
     * 三个条件同时成立才引导：系统有这个开关、当前没有授权、此前从未引导过。
     * 「引导过」记录在 setting 表，保证每次安装最多弹一次说明。
     */
    fun shouldAskOnFirstLaunch(
        sdkInt: Int,
        exactAlarmGranted: Boolean,
        askedBefore: Boolean,
    ): Boolean = requiresPermission(sdkInt) && !exactAlarmGranted && !askedBefore
}
