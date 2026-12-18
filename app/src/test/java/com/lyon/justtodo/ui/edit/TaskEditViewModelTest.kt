package com.lyon.justtodo.ui.edit

import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.domain.model.RepeatRule
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.testing.cancelViewModelScopeForTest
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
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
 * 编辑页 ViewModel 的集成测试：真实内存数据库 + Repository，
 * 覆盖默认值、校验、过期确认、编辑回填与保存后的脏状态。
 *
 * Room 的查询在后台线程执行，不能只靠 advanceUntilIdle 等结果，
 * 因此统一用 [awaitLoaded] / [awaitFinished] 等状态变化，避免竞态。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TaskEditViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository
    private val viewModels = mutableListOf<TaskEditViewModel>()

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

    private fun createViewModel(taskId: Long?): TaskEditViewModel =
        TaskEditViewModel(repository, taskId).also { viewModels += it }

    @Test
    fun newTask_hasDefaultCategoryDueDateAndPriority() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val viewModel = createViewModel(taskId = null)

        val state = viewModel.awaitLoaded()
        assertNull(state.taskId)
        assertEquals("工作", state.categories.first { it.id == state.categoryId }.name)
        assertTrue(state.hasDueDate)
        assertNotNull(state.dueAt)
        assertEquals(Task.PRIORITY_MEDIUM, state.priority)
    }

    @Test
    fun save_blankTitle_showsErrorAndDoesNotCreateTask() = runTest(dispatcher) {
        val viewModel = createViewModel(taskId = null)
        viewModel.awaitLoaded()

        viewModel.onTitleChange("   ")
        viewModel.save()

        assertEquals("请输入任务标题", viewModel.state.value.titleError)
        assertTrue(repository.observeTasks().first().isEmpty())
    }

    @Test
    fun save_pastDueTime_requiresConfirmationThenSaves() = runTest(dispatcher) {
        val viewModel = createViewModel(taskId = null)
        viewModel.awaitLoaded()
        viewModel.onTitleChange("过期任务")
        viewModel.onDueAtChange(System.currentTimeMillis() - 60_000L)

        viewModel.save()

        assertTrue(viewModel.state.value.showPastDueConfirm)
        assertTrue(repository.observeTasks().first().isEmpty())

        viewModel.confirmPastDue()
        viewModel.awaitFinished()

        assertEquals("过期任务", repository.observeTasks().first().single().title)
    }

    @Test
    fun edit_alreadyOverdueTask_doesNotAskForConfirmationAgain() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "逾期任务", dueAt = System.currentTimeMillis() - 60_000L)
        )!!
        val viewModel = createViewModel(taskId = id)
        viewModel.awaitLoaded()

        viewModel.onNoteChange("补充说明")
        viewModel.save()
        viewModel.awaitFinished()

        assertFalse(viewModel.state.value.showPastDueConfirm)
        assertEquals("补充说明", repository.getTask(id)!!.note)
    }

    @Test
    fun edit_existingTask_loadsFieldsAndSavesChanges() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "旧标题", note = "旧备注", priority = Task.PRIORITY_LOW)
        )!!
        val viewModel = createViewModel(taskId = id)

        val loaded = viewModel.awaitLoaded()
        assertEquals("旧标题", loaded.title)
        assertEquals("旧备注", loaded.note)
        assertEquals(Task.PRIORITY_LOW, loaded.priority)
        assertFalse(viewModel.isDirty())

        viewModel.onTitleChange("新标题")
        assertTrue(viewModel.isDirty())
        viewModel.save()
        viewModel.awaitFinished()

        val saved = repository.getTask(id)!!
        assertEquals("新标题", saved.title)
        assertEquals(2, saved.version)
    }

    @Test
    fun createCategoryFromEditor_rejectsDuplicateThenCreatesAndSelects() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val viewModel = createViewModel(taskId = null)
        viewModel.awaitLoaded()

        viewModel.openCategoryEditor()
        viewModel.onCategoryEditorNameChange("学习")
        viewModel.confirmCategoryEditor()
        val duplicate = viewModel.state.first { it.categoryEditor?.nameError != null }
        assertEquals("已存在同名分类", duplicate.categoryEditor?.nameError)

        viewModel.onCategoryEditorNameChange("健身")
        viewModel.confirmCategoryEditor()
        val created = viewModel.state.first { state ->
            state.categoryEditor == null && state.categories.any { it.name == "健身" }
        }
        assertEquals("健身", created.categories.first { it.id == created.categoryId }.name)
        assertTrue(viewModel.isDirty())
    }

    /** EF-1：新建时选择「每周」，默认勾上到期日的星期，保存后规则落库。 */
    @Test
    fun repeat_weeklyDefaultsToDueWeekday_andSavesSerializedRule() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val viewModel = createViewModel(taskId = null)
        val loaded = viewModel.awaitLoaded()
        val dueWeekday = Instant.ofEpochMilli(loaded.dueAt!!)
            .atZone(ZoneId.systemDefault()).dayOfWeek

        viewModel.onTitleChange("每周任务")
        viewModel.onRepeatFrequencyChange(RepeatFrequencyOption.WEEKLY)

        val state = viewModel.state.value
        assertEquals(setOf(dueWeekday), state.repeatWeekdays)
        assertEquals(
            RepeatRule(RepeatRule.Frequency.WEEKLY, weekdays = setOf(dueWeekday)).serialize(),
            state.effectiveRepeatRule?.serialize(),
        )

        viewModel.save()
        viewModel.awaitFinished()

        val saved = repository.observeTasks().first().single()
        assertEquals(state.effectiveRepeatRule?.serialize(), saved.repeatRule)
    }

    /** EF-1：取消每周最后一个已选星期时退回「不重复」，不留下空规则。 */
    @Test
    fun repeat_unselectingLastWeekday_revertsToNoRepeat() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val viewModel = createViewModel(taskId = null)
        viewModel.awaitLoaded()

        viewModel.onRepeatFrequencyChange(RepeatFrequencyOption.WEEKLY)
        val selected = viewModel.state.value.repeatWeekdays.single()

        viewModel.onRepeatWeekdayToggle(selected)

        val state = viewModel.state.value
        assertEquals(RepeatFrequencyOption.NO_REPEAT, state.repeatFrequency)
        assertTrue(state.repeatWeekdays.isEmpty())
        assertNull(state.effectiveRepeatRule)
    }

    /** EF-1：编辑已有定期任务时回填规则，改频率后 isDirty 生效。 */
    @Test
    fun editRepeatingTask_backfillsRuleAndTracksDirtyState() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "晨读", dueAt = System.currentTimeMillis() + 60_000L, repeatRule = "FREQ=DAILY;INTERVAL=3")
        )!!
        val viewModel = createViewModel(taskId = id)

        val loaded = viewModel.awaitLoaded()
        assertEquals(RepeatFrequencyOption.DAILY, loaded.repeatFrequency)
        assertEquals(3, loaded.repeatInterval)
        assertTrue(loaded.repeatEnabledInStore)
        assertFalse(viewModel.isDirty())

        viewModel.onRepeatIntervalChange(5)
        assertTrue(viewModel.isDirty())
    }

    /** EF-1：编辑页「结束重复」立即清空规则并重置表单选项。 */
    @Test
    fun endRepeat_clearsRuleInStoreAndForm() = runTest(dispatcher) {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "早操", dueAt = System.currentTimeMillis() + 60_000L, repeatRule = "FREQ=DAILY")
        )!!
        val viewModel = createViewModel(taskId = id)
        viewModel.awaitLoaded()

        viewModel.endRepeat()
        viewModel.state.first { it.repeatFrequency == RepeatFrequencyOption.NO_REPEAT && !it.repeatEnabledInStore }

        assertNull(repository.getTask(id)!!.repeatRule)
        assertFalse(viewModel.isDirty())
    }

    /** 等到 init 中的加载协程完成。 */
    private suspend fun TaskEditViewModel.awaitLoaded(): TaskEditUiState =
        state.first { !it.loading }

    /** 等到保存协程完成。 */
    private suspend fun TaskEditViewModel.awaitFinished(): TaskEditUiState =
        state.first { it.finished }
}
