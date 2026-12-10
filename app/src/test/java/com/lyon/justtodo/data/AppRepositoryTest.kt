package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.domain.model.TaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
