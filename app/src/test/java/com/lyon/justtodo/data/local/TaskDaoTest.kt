package com.lyon.justtodo.data.local

import com.lyon.justtodo.data.local.dao.TaskDao
import com.lyon.justtodo.data.local.dao.TaskHistoryDao
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.domain.model.Task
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
        // 已完成再次勾选是「重开为进行中」（BR-4.1），不是回到未开始
        assertEquals(TaskStatus.IN_PROGRESS, reopened.status)
        assertNull(reopened.completedAt)
        assertEquals(3, reopened.version)

        // 历史按 changed_at DESC 返回：3000 重开 → 2000 完成 → 1000 创建
        val history = historyDao.observeForTask(id).first()
        assertEquals(listOf("status", "status", "create"), history.map { it.changeType })
        assertEquals("0", history[1].fromValue)
        assertEquals("2", history[1].toValue)
        assertEquals("2", history[0].fromValue)
        assertEquals("1", history[0].toValue)
    }

    /** 按状态机流转：0→1→2→1 每一步都更新状态、完成时间、版本号并写 status 历史。 */
    @Test
    fun setStatusWithHistory_followsStateMachineAndWritesHistory() = runBlocking {
        val id = taskDao.insertTask("准备答辩")

        assertTrue(taskDao.setStatusWithHistory(id, TaskStatus.IN_PROGRESS, 2_000L))
        val inProgress = taskDao.getById(id)!!
        assertEquals(TaskStatus.IN_PROGRESS, inProgress.status)
        assertNull(inProgress.completedAt)
        assertEquals(2, inProgress.version)
        assertEquals(2_000L, inProgress.updatedAt)

        assertTrue(taskDao.setStatusWithHistory(id, TaskStatus.COMPLETED, 3_000L))
        val completed = taskDao.getById(id)!!
        assertEquals(TaskStatus.COMPLETED, completed.status)
        assertEquals(3_000L, completed.completedAt)
        assertEquals(3, completed.version)

        // 重开：2→1，清空完成时间（BR-4.4）
        assertTrue(taskDao.setStatusWithHistory(id, TaskStatus.IN_PROGRESS, 4_000L))
        val reopened = taskDao.getById(id)!!
        assertEquals(TaskStatus.IN_PROGRESS, reopened.status)
        assertNull(reopened.completedAt)
        assertEquals(4, reopened.version)

        val history = historyDao.observeForTask(id).first()
        assertEquals(listOf("status", "status", "status", "create"), history.map { it.changeType })
        assertEquals("2" to "1", history[0].fromValue to history[0].toValue)
        assertEquals("1" to "2", history[1].fromValue to history[1].toValue)
        assertEquals("0" to "1", history[2].fromValue to history[2].toValue)
        assertEquals(listOf(4_000L, 3_000L, 2_000L), history.take(3).map { it.changedAt })
    }

    /** 未开始可以直接完成（0→2），同时记录完成时间。 */
    @Test
    fun setStatusWithHistory_notStartedToCompleted_setsCompletedAt() = runBlocking {
        val id = taskDao.insertTask("直接完成")

        assertTrue(taskDao.setStatusWithHistory(id, TaskStatus.COMPLETED, 2_000L))

        val completed = taskDao.getById(id)!!
        assertEquals(TaskStatus.COMPLETED, completed.status)
        assertEquals(2_000L, completed.completedAt)
        assertEquals(2, completed.version)
        val history = historyDao.observeForTask(id).first()
        assertEquals("0" to "2", history[0].fromValue to history[0].toValue)
    }

    /** 非法流转（原地不动、回退到未开始、越界值）一律拒绝且不写历史。 */
    @Test
    fun setStatusWithHistory_illegalTransition_returnsFalseAndKeepsTask() = runBlocking {
        val id = taskDao.insertTask("不可回退")
        assertTrue(taskDao.setStatusWithHistory(id, TaskStatus.IN_PROGRESS, 2_000L))
        val before = taskDao.getById(id)!!
        val historyBefore = historyDao.observeForTask(id).first()

        // 进行中不能回到未开始，也不能原地切换
        assertFalse(taskDao.setStatusWithHistory(id, TaskStatus.NOT_STARTED, 3_000L))
        assertFalse(taskDao.setStatusWithHistory(id, TaskStatus.IN_PROGRESS, 3_000L))
        // 不认识的取值同样拒绝
        assertFalse(taskDao.setStatusWithHistory(id, 99, 3_000L))

        assertEquals(before, taskDao.getById(id))
        assertEquals(historyBefore, historyDao.observeForTask(id).first())
    }

    /** 基础数据测试：已完成不能回到未开始，只能重开为进行中。 */
    @Test
    fun setStatusWithHistory_completedCannotReturnToNotStarted() = runBlocking {
        val id = taskDao.insertTask("已完成", status = TaskStatus.COMPLETED, completedAt = 1_500L)

        assertFalse(taskDao.setStatusWithHistory(id, TaskStatus.NOT_STARTED, 2_000L))
        assertFalse(taskDao.setStatusWithHistory(id, TaskStatus.COMPLETED, 2_000L))
        assertTrue(taskDao.setStatusWithHistory(id, TaskStatus.IN_PROGRESS, 2_000L))
        assertNull(taskDao.getById(id)!!.completedAt)
    }

    /** 任务不存在或已软删除时按状态机流转返回 false，不写历史。 */
    @Test
    fun setStatusWithHistory_missingOrDeletedTask_returnsFalse() = runBlocking {
        val deletedId = taskDao.insertTask("已删除任务")
        taskDao.softDeleteWithHistory(deletedId, 2_000L)
        val historyBefore = historyDao.observeForTask(deletedId).first()

        assertFalse(taskDao.setStatusWithHistory(deletedId, TaskStatus.COMPLETED, 3_000L))
        assertFalse(taskDao.setStatusWithHistory(999L, TaskStatus.COMPLETED, 3_000L))

        assertEquals(TaskStatus.NOT_STARTED, taskDao.getById(deletedId)!!.status)
        assertEquals(historyBefore, historyDao.observeForTask(deletedId).first())
        assertTrue(historyDao.observeForTask(999L).first().isEmpty())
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

    /** 到期时间相同时按优先级降序，高优先级排在前面（BR-1.8）。 */
    @Test
    fun observeTasks_sameDueDate_ordersByPriorityDesc() = runBlocking {
        taskDao.insertTask("低", dueAt = 100L, priority = Task.PRIORITY_LOW)
        taskDao.insertTask("高", dueAt = 100L, priority = Task.PRIORITY_HIGH)
        taskDao.insertTask("中", dueAt = 100L, priority = Task.PRIORITY_MEDIUM)

        val titles = taskDao.observeTasks().first().map { it.title }
        assertEquals(listOf("高", "中", "低"), titles)
    }

    /** 编辑任务：可编辑字段、版本号与 edit 历史必须在同一事务里更新。 */
    @Test
    fun updateWithHistory_updatesFieldsAndWritesEditHistory() = runBlocking {
        val id = taskDao.insertTask("旧标题")

        val updated = taskDao.updateWithHistory(
            id = id,
            title = "新标题",
            note = "备注",
            categoryId = categoryId,
            dueAt = 5_000L,
            remindOffsetMin = 10,
            priority = Task.PRIORITY_HIGH,
            repeatRule = null,
            now = 2_000L,
        )

        assertTrue(updated)
        val saved = taskDao.getById(id)!!
        assertEquals("新标题", saved.title)
        assertEquals("备注", saved.note)
        assertEquals(5_000L, saved.dueAt)
        assertEquals(10, saved.remindOffsetMin)
        assertEquals(Task.PRIORITY_HIGH, saved.priority)
        assertEquals(2_000L, saved.updatedAt)
        assertEquals(2, saved.version)

        val history = historyDao.observeForTask(id).first()
        assertEquals(listOf("edit", "create"), history.map { it.changeType })
        assertTrue(history[0].fromValue!!.contains("title=旧标题"))
        assertTrue(history[0].toValue!!.contains("title=新标题"))
        assertTrue(history[0].toValue!!.contains("priority=2"))
    }

    /** 已软删除的任务不能再编辑，也不能写 edit 历史。 */
    @Test
    fun updateWithHistory_deletedTask_returnsFalseAndKeepsFields() = runBlocking {
        val id = taskDao.insertTask("原标题")
        taskDao.softDeleteWithHistory(id, 2_000L)

        val updated = taskDao.updateWithHistory(
            id = id,
            title = "新标题",
            note = null,
            categoryId = categoryId,
            dueAt = null,
            remindOffsetMin = null,
            priority = Task.PRIORITY_LOW,
            repeatRule = null,
            now = 3_000L,
        )

        assertFalse(updated)
        assertEquals("原标题", taskDao.getById(id)!!.title)
        assertTrue(historyDao.observeForTask(id).first().none { it.changeType == "edit" })
    }

    /** 恢复软删除：任务重新可见、版本号 +1，并写 restore 历史。 */
    @Test
    fun restoreWithHistory_restoresTaskAndWritesHistory() = runBlocking {
        val id = taskDao.insertTask("误删的任务")
        taskDao.softDeleteWithHistory(id, 2_000L)

        val restored = taskDao.restoreWithHistory(id, 3_000L)

        assertTrue(restored)
        val task = taskDao.getById(id)!!
        assertEquals(0, task.isDeleted)
        assertEquals(3, task.version)
        assertEquals(listOf("误删的任务"), taskDao.observeTasks().first().map { it.title })

        val history = historyDao.observeForTask(id).first()
        assertEquals(listOf("restore", "delete", "create"), history.map { it.changeType })
        assertEquals("1", history[0].fromValue)
        assertEquals("0", history[0].toValue)
    }

    /** 对未删除的任务调用恢复应返回 false，且不产生 restore 历史。 */
    @Test
    fun restoreWithHistory_notDeleted_returnsFalse() = runBlocking {
        val id = taskDao.insertTask("正常任务")

        assertFalse(taskDao.restoreWithHistory(id, 2_000L))
        assertTrue(historyDao.observeForTask(id).first().none { it.changeType == "restore" })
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
        priority: Int = Task.PRIORITY_MEDIUM,
        status: Int = TaskStatus.NOT_STARTED,
        completedAt: Long? = null,
        createdAt: Long = 1_000L,
    ): Long = createWithHistory(
        TaskEntity(
            title = title,
            categoryId = categoryId,
            dueAt = dueAt,
            priority = priority,
            status = status,
            completedAt = completedAt,
            createdAt = createdAt,
            updatedAt = createdAt,
        ),
        createdAt,
    )
}
