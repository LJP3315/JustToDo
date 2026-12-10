package com.lyon.justtodo.domain.notification

/**
 * 通知权限的纯策略。
 *
 * 只做布尔判断、不接触 Android Context，因此可以在 JVM 单元测试里覆盖
 * 「Android 11 无运行时权限 / Android 13 以上首次申请 / 已申请过不再打扰」等分支
 * （需求文档 FR-3、BR-3.8、SR-2、NFR-T1）。
 */
object NotificationPermissionPolicy {

    /** 首个要求运行时申请 POST_NOTIFICATIONS 的系统版本（Android 13 / API 33）。 */
    const val RUNTIME_PERMISSION_SDK = 33

    /**
     * 当前系统是否需要运行时权限。
     *
     * Android 13 起 POST_NOTIFICATIONS 才需要运行时申请；Android 11～12 安装后默认允许，
     * 但用户仍可在系统设置里关闭通知，所以「能否发通知」不能只看这个函数。
     */
    fun requiresRuntimePermission(sdkInt: Int): Boolean = sdkInt >= RUNTIME_PERMISSION_SDK

    /**
     * 首次进入时是否应主动申请通知权限。
     *
     * 三个条件同时成立才申请：系统需要运行时权限、当前没有通知权限、此前从未申请过。
     * 「此前是否申请过」由 `setting` 表持久化，保证每次安装只主动弹一次系统授权框
     * （需求文档 BR-3.8 首次启动申请一次、被拒后不重复；SR-2 首启动引导与按需权限）。
     */
    fun shouldAskOnFirstLaunch(
        sdkInt: Int,
        notificationsEnabled: Boolean,
        askedBefore: Boolean,
    ): Boolean = requiresRuntimePermission(sdkInt) && !notificationsEnabled && !askedBefore

    /** 通知不可用时，首页是否显示常驻提示条（需求文档 BR-3.8、AC-3.6）。 */
    fun shouldShowBanner(notificationsEnabled: Boolean): Boolean = !notificationsEnabled
}
