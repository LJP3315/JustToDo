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
 * 精确闹钟权限协调器的集成测试：真实内存数据库 + 可切换的授权状态。
 *
 * 覆盖「首次进入引导一次」「之后不再打扰」「Android 11 不引导」
 * 以及「从系统设置返回后刷新」几条主线。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExactAlarmPermissionViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository
    private val viewModels = mutableListOf<ExactAlarmPermissionViewModel>()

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
        canScheduleExactAlarms: () -> Boolean,
        sdkInt: Int = 33,
    ) = ExactAlarmPermissionViewModel(repository, canScheduleExactAlarms, sdkInt)
        .also { viewModels += it }

    @Test
    fun firstLaunchWithoutPermission_promptsAndPersistsAskedFlag() = runTest(dispatcher) {
        val viewModel = createViewModel(canScheduleExactAlarms = { false })

        val state = viewModel.state.first { it.isLoaded }

        assertTrue(state.showFirstLaunchPrompt)
        assertFalse(state.exactAlarmGranted)
        // 先落盘再弹层：用户中途杀进程，下次也不会再问。
        assertTrue(repository.wasExactAlarmPermissionAsked())
    }

    @Test
    fun nextLaunchAfterAsking_doesNotPromptAgain() = runTest(dispatcher) {
        val first = createViewModel(canScheduleExactAlarms = { false })
        first.state.first { it.showFirstLaunchPrompt }
        first.onPromptAccepted()

        val second = createViewModel(canScheduleExactAlarms = { false })
        val state = second.state.first { it.isLoaded }

        assertFalse(state.showFirstLaunchPrompt)
    }

    @Test
    fun alreadyGranted_neitherPromptsNorPersists() = runTest(dispatcher) {
        val viewModel = createViewModel(canScheduleExactAlarms = { true })

        val state = viewModel.state.first { it.isLoaded }

        assertTrue(state.exactAlarmGranted)
        assertFalse(state.showFirstLaunchPrompt)
        assertFalse(repository.wasExactAlarmPermissionAsked())
    }

    @Test
    fun android11WithoutPermission_doesNotPromptAndDoesNotPersist() = runTest(dispatcher) {
        val viewModel = createViewModel(canScheduleExactAlarms = { false }, sdkInt = 30)

        val state = viewModel.state.first { it.isLoaded }

        assertFalse(state.showFirstLaunchPrompt)
        assertFalse(repository.wasExactAlarmPermissionAsked())
    }

    @Test
    fun decliningPrompt_hidesPrompt() = runTest(dispatcher) {
        val viewModel = createViewModel(canScheduleExactAlarms = { false })
        viewModel.state.first { it.showFirstLaunchPrompt }

        viewModel.onPromptDeclined()

        assertFalse(viewModel.state.value.showFirstLaunchPrompt)
    }

    @Test
    fun returningFromSettings_refreshesGrantedState() = runTest(dispatcher) {
        var granted = false
        val viewModel = createViewModel(canScheduleExactAlarms = { granted })
        viewModel.state.first { it.isLoaded && it.showFirstLaunchPrompt }
        viewModel.onPromptAccepted()

        // 用户在系统设置里打开了「闹钟和提醒」，回到 App 后刷新。
        granted = true
        viewModel.refresh()

        val state = viewModel.state.first { it.exactAlarmGranted }
        assertTrue(state.exactAlarmGranted)
        assertFalse(state.showFirstLaunchPrompt)
    }
}
