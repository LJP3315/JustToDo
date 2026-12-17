package com.lyon.justtodo.ui.detail

import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.data.local.entity.SettingEntity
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 任务详情页 ViewModel 的集成测试：真实内存数据库 + Repository，
 * 覆盖加载、状态机切换、非法切换提示与删除。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TaskDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository
    private val viewModels = mutableListOf<TaskDetailViewModel>()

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

    private fun createViewModel(id: Long): TaskDetailViewModel =
        TaskDetailViewModel(repository, id).also { viewModels += it }

    @Test
    fun loadsTaskCategoriesHistoryAndDefaultRemindOffset() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val id = repository.addTask(TaskDraft(title = "写周报", note = "周五前"))!!
        repository.setStatus(id, TaskStatus.IN_PROGRESS)
        val viewModel = createViewModel(id)

        val state = viewModel.awaitLoaded()

        assertFalse(state.loading)
        assertEquals("写周报", state.task?.title)
        assertEquals("周五前", state.task?.note)
        assertEquals(TaskStatus.IN_PROGRESS, state.task?.status)
        assertEquals(listOf("工作", "学习", "生活"), state.categories.map { it.name })
        // 历史最新在前：进行中 → 创建
        assertEquals(listOf("status", "create"), state.history.map { it.changeType })
        assertEquals(10, state.defaultRemindOffsetMin)
        assertTrue(state.notificationEnabled)
        assertFalse(state.deleted)
        assertEquals("工作", state.categoryNames[state.task!!.categoryId])
    }

    @Test
    fun loadsDefaultRemindOffsetFromSettings() = runTest(dispatcher) {
        repository.seedIfEmpty()
        db.settingDao().put(SettingEntity("default_remind_offset", "15"))
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        val viewModel = createViewModel(id)

        val state = viewModel.awaitLoaded()

        assertEquals(15, state.defaultRemindOffsetMin)
    }

    @Test
    fun missingTask_publishesNullTaskAfterLoading() = runTest(dispatcher) {
        val viewModel = createViewModel(999L)

        val state = viewModel.awaitLoaded()

        assertFalse(state.loading)
        assertNull(state.task)
        assertTrue(state.history.isEmpty())
    }

    @Test
    fun setStatus_legalTransitionUpdatesTaskAndHistory() = runTest(dispatcher) {
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        val viewModel = createViewModel(id)
        viewModel.awaitLoaded()

        viewModel.setStatus(TaskStatus.IN_PROGRESS)
        val inProgress = viewModel.uiState.first { it.task?.status == TaskStatus.IN_PROGRESS }
        assertNull(inProgress.task?.completedAt)

        viewModel.setStatus(TaskStatus.COMPLETED)
        // combine 可能先用旧历史发射新状态，等到历史也落库再断言
        val completed = viewModel.uiState.first {
            it.task?.status == TaskStatus.COMPLETED && it.history.size == 3
        }
        assertNotNull(completed.task?.completedAt)
        assertEquals(
            listOf("status", "status", "create"),
            completed.history.map { it.changeType },
        )
    }

    @Test
    fun setStatus_illegalTransitionPublishesMessageAndKeepsState() = runTest(dispatcher) {
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        repository.setStatus(id, TaskStatus.IN_PROGRESS)
        val viewModel = createViewModel(id)
        viewModel.awaitLoaded()

        viewModel.setStatus(TaskStatus.NOT_STARTED)
        advanceUntilIdle()

        assertEquals("无法切换到该状态", viewModel.message.value)
        assertEquals(TaskStatus.IN_PROGRESS, repository.getTask(id)!!.status)

        viewModel.clearMessage()
        assertNull(viewModel.message.value)
    }

    @Test
    fun delete_marksDeletedAndHidesTask() = runTest(dispatcher) {
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        val viewModel = createViewModel(id)
        viewModel.awaitLoaded()

        viewModel.delete()
        val state = viewModel.uiState.first { it.deleted }

        assertTrue(state.deleted)
        assertNull(repository.getTask(id))
    }

    @Test
    fun setStatus_afterDeletePublishesMessage() = runTest(dispatcher) {
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        val viewModel = createViewModel(id)
        viewModel.awaitLoaded()
        viewModel.delete()
        viewModel.uiState.first { it.deleted }

        viewModel.setStatus(TaskStatus.COMPLETED)
        advanceUntilIdle()

        assertEquals("无法切换到该状态", viewModel.message.value)
    }

    /** 等到 combine 首次发射、loading 变为 false。 */
    private suspend fun TaskDetailViewModel.awaitLoaded(): TaskDetailUiState =
        uiState.first { !it.loading }
}
