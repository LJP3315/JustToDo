package com.lyon.justtodo.ui.home

import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * ViewModel 的集成测试：用真实的内存数据库 + Repository，
 * 验证「界面状态 = 数据库查询结果」这条链路，而不是 mock 行为。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var db: AppDatabase
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        db = createTestDatabase()
        viewModel = HomeViewModel(AppRepository(db))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun addTask_publishesTaskFromDatabase() = runTest(dispatcher) {
        viewModel.addTask("  写测试  ")
        advanceUntilIdle()

        val task = viewModel.tasks.first { it.isNotEmpty() }.single()

        assertEquals("写测试", task.title)
    }

    @Test
    fun toggleTask_publishesCompletedState() = runTest(dispatcher) {
        viewModel.addTask("跑 5 公里")
        advanceUntilIdle()
        val id = viewModel.tasks.first { it.isNotEmpty() }.single().id

        viewModel.toggleTask(id)
        advanceUntilIdle()

        val completed = viewModel.tasks.first { it.isNotEmpty() && it.single().isCompleted }.single()
        assertTrue(completed.isCompleted)
    }

    @Test
    fun deleteThenRestoreTask_returnsTaskToVisibleList() = runTest(dispatcher) {
        viewModel.addTask("买菜")
        advanceUntilIdle()
        val id = viewModel.tasks.first { it.isNotEmpty() }.single().id

        viewModel.deleteTask(id)
        advanceUntilIdle()
        // 软删除后首页立刻看不到该任务
        assertTrue(viewModel.tasks.first { it.isEmpty() }.isEmpty())

        viewModel.restoreTask(id)
        advanceUntilIdle()
        // 撤销后任务恢复，且仍保持未完成状态
        val restored = viewModel.tasks.first { it.isNotEmpty() }.single()
        assertEquals("买菜", restored.title)
        assertFalse(restored.isCompleted)
    }
}
