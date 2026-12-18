package com.lyon.justtodo.ui.home

import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.testing.cancelViewModelScopeForTest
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
    private val viewModels = mutableListOf<HomeViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        db = createTestDatabase()
        viewModel = HomeViewModel(AppRepository(db)).also { viewModels += it }
    }

    @After
    fun tearDown() {
        // 先停掉 ViewModel 协程再关库，避免关库后的查询变成未捕获异常泄漏到别的用例。
        viewModels.forEach { it.cancelViewModelScopeForTest() }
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
    fun setStatus_publishesStateMachineTransitions() = runTest(dispatcher) {
        viewModel.addTask("写周报")
        advanceUntilIdle()
        val id = viewModel.tasks.first { it.isNotEmpty() }.single().id

        viewModel.setStatus(id, TaskStatus.IN_PROGRESS)
        advanceUntilIdle()
        val inProgress = viewModel.tasks.first { it.singleOrNull()?.status == TaskStatus.IN_PROGRESS }.single()
        assertEquals(TaskStatus.IN_PROGRESS, inProgress.status)

        // 非法流转（进行中 → 未开始）不改变任务
        viewModel.setStatus(id, TaskStatus.NOT_STARTED)
        advanceUntilIdle()
        val unchanged = viewModel.tasks.first { it.singleOrNull()?.status == TaskStatus.IN_PROGRESS }.single()
        assertEquals(TaskStatus.IN_PROGRESS, unchanged.status)

        viewModel.setStatus(id, TaskStatus.COMPLETED)
        advanceUntilIdle()
        val completed = viewModel.tasks.first { it.singleOrNull()?.status == TaskStatus.COMPLETED }.single()
        assertTrue(completed.isCompleted)

        viewModel.setStatus(id, TaskStatus.IN_PROGRESS)
        advanceUntilIdle()
        val reopened = viewModel.tasks.first { it.singleOrNull()?.status == TaskStatus.IN_PROGRESS }.single()
        assertFalse(reopened.isCompleted)
    }

    @Test
    fun categoriesWithCount_badgeMatchesUnfinishedTasksForFiltering() = runTest(dispatcher) {
        val repository = AppRepository(db)
        repository.seedIfEmpty()
        val studyId = db.categoryDao().getByName("学习")!!.id
        repository.addTask(TaskDraft(title = "未完成", categoryId = studyId))
        val doneId = repository.addTask(TaskDraft(title = "已完成", categoryId = studyId))!!
        repository.toggleTask(doneId)
        val vm = HomeViewModel(repository).also { viewModels += it }

        val counts = vm.categoriesWithCount.first { it.isNotEmpty() }

        val study = counts.first { it.name == "学习" }
        assertEquals(1, study.activeCount)
        assertEquals(2, study.totalCount)
        // 角标（未完成数）与按分类筛选后的未完成任务条数一致
        val filtered = repository.observeTasksByCategory(studyId).first()
        assertEquals(2, filtered.size)
        assertEquals(study.activeCount, filtered.count { !it.isCompleted })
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
