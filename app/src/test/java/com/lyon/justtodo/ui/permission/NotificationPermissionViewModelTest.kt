package com.lyon.justtodo.ui.permission

import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.testing.cancelViewModelScopeForTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 通知权限协调器的集成测试：真实内存数据库 + 可切换的授权状态。
 *
 * 覆盖「第一次进入申请一次」「之后只提示不打扰」「授权后提示消失」三条主线，
 * 以及 Android 12 没有运行时权限、用户拒绝后降级两个分支。
 *
 * 注意：ViewModel 读写的是真实的 Room 数据库，Room 在 IO 线程执行 SQL。
 * 所以这里不用 advanceUntilIdle()（它只推进测试调度器、不等待 IO），
 * 而是用 state.first { 条件 } 等待界面真正进入目标状态。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationPermissionViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository
    private val viewModels = mutableListOf<NotificationPermissionViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        db = createTestDatabase()
        repository = AppRepository(db)
    }

    @After
    fun tearDown() {
        // 先停掉 ViewModel 协程再关库，避免关库后的查询变成未捕获异常泄漏到别的用例。
        viewModels.forEach { it.cancelViewModelScopeForTest() }
        Dispatchers.resetMain()
        db.close()
    }

    private fun createViewModel(
        isGranted: () -> Boolean,
        sdkInt: Int = 33,
    ) = NotificationPermissionViewModel(repository, isGranted, sdkInt)
        .also { viewModels += it }

    @Test
    fun firstLaunchWithoutPermission_promptsAndPersistsAskedFlag() = runTest(dispatcher) {
        val viewModel = createViewModel(isGranted = { false })

        val state = viewModel.state.first { it.showFirstLaunchPrompt }

        assertFalse(state.showBanner)
        // 先落盘再弹层：即使进程此刻被杀，下次也不会再问。
        assertTrue(repository.wasNotificationPermissionAsked())
    }

    @Test
    fun nextLaunchAfterAsking_doesNotPromptAgainAndShowsBanner() = runTest(dispatcher) {
        val first = createViewModel(isGranted = { false })
        first.state.first { it.showFirstLaunchPrompt }
        first.onPromptAccepted()

        val second = createViewModel(isGranted = { false })
        val state = second.state.first { it.showBanner }

        assertFalse(state.showFirstLaunchPrompt)
    }

    @Test
    fun alreadyGranted_neitherPromptsNorShowsBanner() = runTest(dispatcher) {
        val viewModel = createViewModel(isGranted = { true })

        val state = viewModel.state.first { it.notificationsEnabled }

        assertFalse(state.showFirstLaunchPrompt)
        assertFalse(state.showBanner)
    }

    @Test
    fun android12WithoutPermission_showsBannerWithoutPrompt() = runTest(dispatcher) {
        val viewModel = createViewModel(isGranted = { false }, sdkInt = 32)

        val state = viewModel.state.first { it.showBanner }

        assertFalse(state.showFirstLaunchPrompt)
        // Android 12 不需要运行时权限，不应写入「已申请」记录。
        assertFalse(repository.wasNotificationPermissionAsked())
    }

    @Test
    fun decliningPrompt_fallsBackToBanner() = runTest(dispatcher) {
        val viewModel = createViewModel(isGranted = { false })
        viewModel.state.first { it.showFirstLaunchPrompt }

        viewModel.onPromptDeclined()

        assertFalse(viewModel.state.value.showFirstLaunchPrompt)
        assertTrue(viewModel.state.value.showBanner)
    }

    @Test
    fun deniedSystemDialog_showsBanner_thenGrantingLaterHidesIt() = runTest(dispatcher) {
        var granted = false
        val viewModel = createViewModel(isGranted = { granted })
        viewModel.state.first { it.showFirstLaunchPrompt }
        viewModel.onPromptAccepted()

        viewModel.onPermissionResult()
        assertTrue(viewModel.state.first { it.showBanner }.showBanner)

        // 用户随后在系统设置里手动打开通知，回到前台刷新。
        granted = true
        viewModel.refresh()
        val state = viewModel.state.first { it.notificationsEnabled && !it.showBanner }

        assertTrue(state.notificationsEnabled)
    }
}
