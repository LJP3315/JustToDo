package com.lyon.justtodo.data.local

import com.lyon.justtodo.data.local.dao.TaskDao
import com.lyon.justtodo.data.local.dao.TaskHistoryDao
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.domain.model.TaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * TaskDao 的行为测试：建表、事务、状态切换、软删除与排序。
 *
 * 每个测试用独立的内存数据库，因此可以放心断言全表内容。
 */
class TaskDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var taskDao: TaskDao
    private lateinit var historyDao: TaskHistoryDao
    private var categoryId = 0L

    @Before
    fun setUp() = runBlocking {
        db = createTestDatabase()
        taskDao = db.taskDao()
        historyDao = db.taskHistoryDao()
        categoryId = db.categoryDao().insert(
            CategoryEntity(
                name = "工作",
                color = 0xFF5B5BD6.toInt(),
                sortOrder = 0,
                isBuiltin = 1,
                createdAt = 0L,
            )
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    /** createWithHistory 必须在同一事务里写 task 与 task_history。 */
    @Test
    fun createWithHistory_writesTaskAndCreateHistory() = runBlocking {
        val id = taskDao.insertTask("写周报")

        val saved = taskDao.getById(id)!!
        assertEquals("写周报", saved.title)
        assertEquals(categoryId, saved.categoryId)
        assertEquals(TaskStatus.NOT_STARTED, saved.status)
        assertEquals(1, saved.version)
        assertEquals(0, saved.isDeleted)

        val history = historyDao.observeForTask(id).first()
        assertEquals(1, history.size)
        assertEquals("create", history[0].changeType)
        assertEquals("0", history[0].toValue)
    }

    /** 勾选完成再取消完成：状态、completed_at、version 与历史都要成对变化。 */
    @Test
    fun toggleStatusWithHistory_togglesCompletionAndBumpsVersion() = runBlocking {
        val id = taskDao.insertTask("跑 5 公里")

        taskDao.toggleStatusWithHistory(id, 2_000L)
        val completed = taskDao.getById(id)!!
        assertEquals(TaskStatus.COMPLETED, completed.status)
        assertEquals(2_000L, completed.completedAt)
        assertEquals(2, completed.version)

        taskDao.toggleStatusWithHistory(id, 3_000L)
        val reopened = taskDao.getById(id)!!
        assertEquals(TaskStatus.NOT_STARTED, reopened.status)
        assertNull(reopened.completedAt)
        assertEquals(3, reopened.version)

        // 历史按 changed_at DESC 返回：3000 取消完成 → 2000 完成 → 1000 创建
        val history = historyDao.observeForTask(id).first()
        assertEquals(listOf("status", "status", "create"), history.map { it.changeType })
        assertEquals("0", history[1].fromValue)
        assertEquals("2", history[1].toValue)
        assertEquals("2", history[0].fromValue)
        assertEquals("0", history[0].toValue)
    }

    /** 软删除：is_deleted=1、version+1、列表查不到，但行还在，历史只记一次。 */
    @Test
    fun softDeleteWithHistory_marksDeletedAndOnlyRecordsOnce() = runBlocking {
        val id = taskDao.insertTask("旧任务")

        taskDao.softDeleteWithHistory(id, 2_000L)
        val deleted = taskDao.getById(id)!!
        assertEquals(1, deleted.isDeleted)
        assertEquals(2, deleted.version)
        assertTrue(taskDao.observeTasks().first().isEmpty())

        val history = historyDao.observeForTask(id).first()
        assertEquals(listOf("delete", "create"), history.map { it.changeType })
        assertEquals("0", history[0].fromValue)
        assertEquals("1", history[0].toValue)

        // 重复删除是幂等，不能再补一条历史
        taskDao.softDeleteWithHistory(id, 3_000L)
        assertEquals(2, historyDao.observeForTask(id).first().size)
    }

    /** 首页排序：未完成优先，未完成按 due_at 升序（无截止最后），已完成按完成时间降序。 */
    @Test
    fun observeTasks_ordersByStatusDueDateAndCompletionTime() = runBlocking {
        taskDao.insertTask("已完成", status = TaskStatus.COMPLETED, completedAt = 9_000L, dueAt = 100L)
        taskDao.insertTask("100", dueAt = 100L)
        taskDao.insertTask("50", dueAt = 50L)
        taskDao.insertTask("无截止", dueAt = null)

        val titles = taskDao.observeTasks().first().map { it.title }
        assertEquals(listOf("50", "100", "无截止", "已完成"), titles)
    }

    /** 对不存在的 id 做状态切换不应崩溃，也不应写历史。 */
    @Test
    fun toggleStatusWithHistory_missingTask_doesNothing() = runBlocking {
        taskDao.toggleStatusWithHistory(999L, 1_000L)
        assertNull(taskDao.getById(999L))
        assertTrue(historyDao.observeForTask(999L).first().isEmpty())
    }

    private suspend fun TaskDao.insertTask(
        title: String,
        dueAt: Long? = null,
        status: Int = TaskStatus.NOT_STARTED,
        completedAt: Long? = null,
        createdAt: Long = 1_000L,
    ): Long = createWithHistory(
        TaskEntity(
            title = title,
            categoryId = categoryId,
            dueAt = dueAt,
            status = status,
            completedAt = completedAt,
            createdAt = createdAt,
            updatedAt = createdAt,
        ),
        createdAt,
    )
}
