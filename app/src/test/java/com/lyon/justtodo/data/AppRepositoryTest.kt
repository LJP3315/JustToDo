package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.data.local.entity.SettingEntity
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.domain.model.TaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Repository 的契约测试：标题清洗、默认分类、种子数据、领域模型映射，
 * 以及「界面层只依赖 Flow」的读写路径。
 */
class AppRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = createTestDatabase()
        repository = AppRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun addTask_trimsTitle() = runBlocking {
        repository.addTask("  买菜  ")

        val tasks = repository.observeTasks().first()
        assertEquals(listOf("买菜"), tasks.map { it.title })
    }

    @Test
    fun addTask_ignoresBlankTitle() = runBlocking {
        repository.addTask("   ")

        assertTrue(repository.observeTasks().first().isEmpty())
    }

    @Test
    fun addTask_truncatesTo50Chars() = runBlocking {
        repository.addTask("x".repeat(80))

        assertEquals(50, repository.observeTasks().first().single().title.length)
    }

    @Test
    fun addTask_createsDefaultCategoryWhenDatabaseIsEmpty() = runBlocking {
        repository.addTask("第一个任务")

        val categories = db.categoryDao().getAll()
        assertEquals(1, categories.size)
        assertEquals("工作", categories[0].name)
        assertEquals(categories[0].id, repository.observeTasks().first()[0].categoryId)
    }

    @Test
    fun seedIfEmpty_insertsBuiltinCategoriesAndSettings() = runBlocking {
        repository.seedIfEmpty()

        val categories = db.categoryDao().getAll().sortedBy { it.sortOrder }
        assertEquals(listOf("工作", "学习", "生活"), categories.map { it.name })
        assertEquals("10", db.settingDao().getValue("default_remind_offset"))
        assertEquals("true", db.settingDao().getValue("notification_enabled"))
        assertEquals("system", db.settingDao().getValue("theme"))
    }

    @Test
    fun seedIfEmpty_isIdempotent() = runBlocking {
        repository.seedIfEmpty()
        repository.seedIfEmpty()

        assertEquals(3, db.categoryDao().count())
    }

    @Test
    fun seedIfEmpty_doesNotReseedAfterDeletingAllTasks() = runBlocking {
        repository.seedIfEmpty()
        repository.addTask("任务")
        repository.deleteTask(repository.observeTasks().first().single().id)

        repository.seedIfEmpty()

        assertEquals(3, db.categoryDao().count())
    }

    @Test
    fun toggleTask_updatesBothDirections() = runBlocking {
        repository.addTask("任务")
        val id = repository.observeTasks().first().single().id

        repository.toggleTask(id)
        val completed = repository.observeTasks().first().single()
        assertTrue(completed.isCompleted)
        assertEquals(TaskStatus.COMPLETED, completed.status)
        assertNotNull(completed.completedAt)

        repository.toggleTask(id)
        val reopened = repository.observeTasks().first().single()
        assertFalse(reopened.isCompleted)
        // 已完成再次勾选是重开为进行中（BR-4.1），并清空完成时间
        assertEquals(TaskStatus.IN_PROGRESS, reopened.status)
        assertNull(reopened.completedAt)
    }

    @Test
    fun setStatus_followsStateMachineAndClearsCompletedAtOnReopen() = runBlocking {
        val id = repository.addTask(TaskDraft(title = "答辩"))!!

        assertTrue(repository.setStatus(id, TaskStatus.IN_PROGRESS))
        assertEquals(TaskStatus.IN_PROGRESS, repository.getTask(id)!!.status)
        assertNull(repository.getTask(id)!!.completedAt)

        assertTrue(repository.setStatus(id, TaskStatus.COMPLETED))
        val completed = repository.getTask(id)!!
        assertEquals(TaskStatus.COMPLETED, completed.status)
        assertNotNull(completed.completedAt)

        // 重开：2→1，清空完成时间
        assertTrue(repository.setStatus(id, TaskStatus.IN_PROGRESS))
        val reopened = repository.getTask(id)!!
        assertEquals(TaskStatus.IN_PROGRESS, reopened.status)
        assertNull(reopened.completedAt)

        val history = repository.observeHistory(id).first()
        assertEquals(
            listOf("status", "status", "status", "create"),
            history.map { it.changeType },
        )
        assertEquals("2", history[0].fromValue)
        assertEquals("1", history[0].toValue)
    }

    @Test
    fun setStatus_illegalOrMissing_returnsFalseWithoutHistory() = runBlocking {
        val id = repository.addTask(TaskDraft(title = "任务"))!!

        // 未开始不能切回未开始，也不能切到不存在的状态
        assertFalse(repository.setStatus(id, TaskStatus.NOT_STARTED))
        assertFalse(repository.setStatus(id, 99))
        assertFalse(repository.setStatus(999L, TaskStatus.COMPLETED))

        assertEquals(TaskStatus.NOT_STARTED, repository.getTask(id)!!.status)
        assertEquals(1, repository.getTask(id)!!.version)
        assertEquals(listOf("create"), repository.observeHistory(id).first().map { it.changeType })

        // 进行中不能回退到未开始
        assertTrue(repository.setStatus(id, TaskStatus.IN_PROGRESS))
        assertFalse(repository.setStatus(id, TaskStatus.NOT_STARTED))
        assertEquals(TaskStatus.IN_PROGRESS, repository.getTask(id)!!.status)
    }

    @Test
    fun observeTask_emitsTaskAndNullAfterDelete() = runBlocking {
        val id = repository.addTask(TaskDraft(title = "任务"))!!

        assertEquals("任务", repository.observeTask(id).first()?.title)
        assertNull(repository.observeTask(999L).first())

        repository.deleteTask(id)
        // 已软删除的任务对详情页不可见
        assertNull(repository.observeTask(id).first())
    }

    @Test
    fun observeHistory_returnsNewestFirst() = runBlocking {
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        repository.setStatus(id, TaskStatus.IN_PROGRESS)

        val history = repository.observeHistory(id).first()

        assertEquals(listOf("status", "create"), history.map { it.changeType })
        assertEquals(id, history[0].taskId)
        assertEquals("0", history[0].fromValue)
        assertEquals("1", history[0].toValue)
    }

    @Test
    fun observeTaskStats_recalculatesFromVisibleTasks() = runBlocking {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.of(2026, 12, 9, 15, 0).atZone(zone).toInstant().toEpochMilli()
        val laterToday = LocalDateTime.of(2026, 12, 9, 18, 0).atZone(zone).toInstant().toEpochMilli()
        val earlierToday = LocalDateTime.of(2026, 12, 9, 10, 0).atZone(zone).toInstant().toEpochMilli()
        repository.addTask(TaskDraft(title = "今天晚些到期", dueAt = laterToday))
        val overdueId = repository.addTask(TaskDraft(title = "已逾期", dueAt = earlierToday))!!

        val stats = repository.observeTaskStats(nowProvider = { now }).first()
        assertEquals(2, stats.todayDueCount)
        assertEquals(1, stats.overdueCount)
        assertEquals(2, stats.weekDueCount)

        // 完成逾期任务后，逾期数实时减少
        repository.setStatus(overdueId, TaskStatus.COMPLETED)
        val updated = repository.observeTaskStats(nowProvider = { now }).first()
        assertEquals(0, updated.overdueCount)
        assertEquals(2, updated.todayDueCount)

        // 软删除后不再参与统计
        repository.deleteTask(overdueId)
        val afterDelete = repository.observeTaskStats(nowProvider = { now }).first()
        assertEquals(1, afterDelete.todayDueCount)
        assertEquals(1, afterDelete.weekDueCount)
    }

    @Test
    fun deleteTask_hidesTaskButKeepsDeleteHistory() = runBlocking {
        repository.addTask("任务")
        val id = repository.observeTasks().first().single().id

        repository.deleteTask(id)

        assertTrue(repository.observeTasks().first().isEmpty())
        val deleteCount = db.taskHistoryDao().observeForTask(id).first()
            .count { it.changeType == "delete" }
        assertEquals(1, deleteCount)
    }

    @Test
    fun addTask_defaultsToMediumPriorityAndNoDueDate() = runBlocking {
        repository.addTask("任务")

        val task = repository.observeTasks().first().single()
        assertEquals(1, task.priority)
        assertNull(task.dueAt)
    }

    @Test
    fun addTask_draft_persistsAllEditableFields() = runBlocking {
        repository.seedIfEmpty()
        val categoryId = db.categoryDao().getAll().first { it.name == "学习" }.id

        val id = repository.addTask(
            TaskDraft(
                title = "  背单词  ",
                note = "第 1 单元",
                categoryId = categoryId,
                dueAt = 5_000L,
                remindOffsetMin = 10,
                priority = Task.PRIORITY_HIGH,
            )
        )

        assertNotNull(id)
        val task = repository.getTask(id!!)!!
        assertEquals("背单词", task.title)
        assertEquals("第 1 单元", task.note)
        assertEquals(categoryId, task.categoryId)
        assertEquals(5_000L, task.dueAt)
        assertEquals(10, task.remindOffsetMin)
        assertEquals(Task.PRIORITY_HIGH, task.priority)
        assertEquals(TaskStatus.NOT_STARTED, task.status)
    }

    @Test
    fun updateTask_updatesAllEditableFieldsAndBumpsVersion() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(TaskDraft(title = "旧任务"))!!
        val categoryId = db.categoryDao().getAll().last().id

        val updated = repository.updateTask(
            TaskDraft(
                id = id,
                title = "  新任务  ",
                note = "新备注",
                categoryId = categoryId,
                dueAt = 9_000L,
                remindOffsetMin = 30,
                priority = Task.PRIORITY_LOW,
            )
        )

        assertTrue(updated)
        val task = repository.getTask(id)!!
        assertEquals("新任务", task.title)
        assertEquals("新备注", task.note)
        assertEquals(categoryId, task.categoryId)
        assertEquals(9_000L, task.dueAt)
        assertEquals(30, task.remindOffsetMin)
        assertEquals(Task.PRIORITY_LOW, task.priority)
        assertEquals(2, task.version)
    }

    @Test
    fun updateTask_returnsFalseForDeletedOrMissingTask() = runBlocking {
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        repository.deleteTask(id)

        assertFalse(repository.updateTask(TaskDraft(id = id, title = "改名")))
        assertFalse(repository.updateTask(TaskDraft(id = 999L, title = "不存在")))
    }

    @Test
    fun restoreTask_makesDeletedTaskVisibleAgain() = runBlocking {
        val id = repository.addTask(TaskDraft(title = "任务"))!!
        repository.deleteTask(id)
        assertNull(repository.getTask(id))

        assertTrue(repository.restoreTask(id))
        assertEquals("任务", repository.getTask(id)?.title)
        // 已恢复的任务不能重复恢复
        assertFalse(repository.restoreTask(id))
    }

    @Test
    fun getDefaultRemindOffsetMin_readsSetting() = runBlocking {
        repository.seedIfEmpty()
        assertEquals(10, repository.getDefaultRemindOffsetMin())

        db.settingDao().put(SettingEntity("default_remind_offset", "15"))

        assertEquals(15, repository.getDefaultRemindOffsetMin())
    }

    @Test
    fun getCategories_returnsSeedDataInSortOrder() = runBlocking {
        repository.seedIfEmpty()

        val categories = repository.getCategories()

        assertEquals(listOf("工作", "学习", "生活"), categories.map { it.name })
        assertTrue(categories.all { it.isBuiltin })
    }

    @Test
    fun observeCategories_emitsVisibleCategoriesInSortOrder() = runBlocking {
        repository.seedIfEmpty()

        val categories = repository.observeCategories().first()

        assertEquals(listOf("工作", "学习", "生活"), categories.map { it.name })
        // 首页标签需要颜色，确认领域模型映射没有丢字段
        assertTrue(categories.all { it.color != 0 })
    }

    @Test
    fun notificationPermissionAsked_isFalseUntilRecorded() = runBlocking {
        assertFalse(repository.wasNotificationPermissionAsked())

        repository.markNotificationPermissionAsked()

        assertTrue(repository.wasNotificationPermissionAsked())
    }

    @Test
    fun markNotificationPermissionAsked_isIdempotent() = runBlocking {
        repository.markNotificationPermissionAsked()
        repository.markNotificationPermissionAsked()

        assertTrue(repository.wasNotificationPermissionAsked())
        assertEquals("true", db.settingDao().getValue("notification_permission_asked"))
    }

    @Test
    fun exactAlarmPermissionAsked_isFalseUntilRecorded() = runBlocking {
        assertFalse(repository.wasExactAlarmPermissionAsked())

        repository.markExactAlarmPermissionAsked()

        assertTrue(repository.wasExactAlarmPermissionAsked())
        assertEquals("true", db.settingDao().getValue("exact_alarm_permission_asked"))
    }
}
