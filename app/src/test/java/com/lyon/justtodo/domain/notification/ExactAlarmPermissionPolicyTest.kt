package com.lyon.justtodo.domain.notification

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 精确闹钟权限纯策略的边界测试。
 *
 * 判断逻辑决定「首次进入时是否引导一次」，按系统版本与授权状态逐个覆盖。
 */
class ExactAlarmPermissionPolicyTest {

    @Test
    fun requiresPermission_startsFromAndroid12() {
        assertFalse(ExactAlarmPermissionPolicy.requiresPermission(30))
        assertTrue(ExactAlarmPermissionPolicy.requiresPermission(31))
        assertTrue(ExactAlarmPermissionPolicy.requiresPermission(37))
    }

    @Test
    fun shouldAskOnFirstLaunch_needsPermissionSystemAndNoGrantAndNoHistory() {
        assertTrue(
            ExactAlarmPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 33,
                exactAlarmGranted = false,
                askedBefore = false,
            )
        )
    }

    @Test
    fun shouldAskOnFirstLaunch_doesNotAskWhenAlreadyGranted() {
        assertFalse(
            ExactAlarmPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 33,
                exactAlarmGranted = true,
                askedBefore = false,
            )
        )
    }

    @Test
    fun shouldAskOnFirstLaunch_doesNotAskTwice() {
        assertFalse(
            ExactAlarmPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 33,
                exactAlarmGranted = false,
                askedBefore = true,
            )
        )
    }

    @Test
    fun shouldAskOnFirstLaunch_doesNotAskBeforeAndroid12() {
        assertFalse(
            ExactAlarmPermissionPolicy.shouldAskOnFirstLaunch(
                sdkInt = 30,
                exactAlarmGranted = false,
                askedBefore = false,
            )
        )
    }
}
