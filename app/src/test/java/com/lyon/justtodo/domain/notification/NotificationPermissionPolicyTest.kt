package com.lyon.justtodo.domain.notification

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知权限纯策略的边界测试。
 *
 * 这些判断决定「什么时候弹系统授权框、什么时候只显示提示条」，
 * 是权限流程里最容易出错的部分，所以按系统版本与状态逐个覆盖（NFR-T1）。
 */
class NotificationPermissionPolicyTest {

    @Test
    fun requiresRuntimePermission_startsFromAndroid13() {
        assertFalse(NotificationPermissionPolicy.requiresRuntimePermission(30))
        assertFalse(NotificationPermissionPolicy.requiresRuntimePermission(32))
        assertTrue(NotificationPermissionPolicy.requiresRuntimePermission(33))
        assertTrue(NotificationPermissionPolicy.requiresRuntimePermission(37))
    }

    @Test
    fun shouldAskOnFirstLaunch_needsRuntimePermissionAndNoGrantAndNoHistory() {
        assertTrue(
            NotificationPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 33,
                notificationsEnabled = false,
                askedBefore = false,
            )
        )
    }

    @Test
    fun shouldAskOnFirstLaunch_doesNotAskWhenAlreadyGranted() {
        assertFalse(
            NotificationPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 33,
                notificationsEnabled = true,
                askedBefore = false,
            )
        )
    }

    @Test
    fun shouldAskOnFirstLaunch_doesNotAskTwice() {
        assertFalse(
            NotificationPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 33,
                notificationsEnabled = false,
                askedBefore = true,
            )
        )
    }

    @Test
    fun shouldAskOnFirstLaunch_doesNotAskBeforeAndroid13() {
        assertFalse(
            NotificationPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 32,
                notificationsEnabled = false,
                askedBefore = false,
            )
        )
    }

    @Test
    fun shouldShowBanner_onlyWhenNotificationsAreUnavailable() {
        assertFalse(NotificationPermissionPolicy.shouldShowBanner(notificationsEnabled = true))
        assertTrue(NotificationPermissionPolicy.shouldShowBanner(notificationsEnabled = false))
    }
}
