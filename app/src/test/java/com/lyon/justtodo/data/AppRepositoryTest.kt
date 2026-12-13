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
        assertEquals("0", db.settingDao().getValue("default_remind_offset"))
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

        repository.toggleTask(id)
        assertFalse(repository.observeTasks().first().single().isCompleted)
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
        assertEquals(0, repository.getDefaultRemindOffsetMin())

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
