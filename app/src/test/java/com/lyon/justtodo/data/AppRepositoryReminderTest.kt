package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.reminder.ReminderScheduler
import com.lyon.justtodo.domain.reminder.ReminderTime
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
 * 仓库与提醒调度的联动测试。
 *
 * 用假调度器记录「排了哪些任务、取消了哪些任务」，不依赖真机闹钟；
 * 触发时刻的计算复用真实的 [ReminderTime]，保证测试与线上行为一致。
 */
class AppRepositoryReminderTest {

    private lateinit var db: AppDatabase
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var repository: AppRepository

    private val minute = 60_000L

    @Before
    fun setUp() {
        db = createTestDatabase()
        scheduler = FakeReminderScheduler()
        repository = AppRepository(db, scheduler)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun addTask_withFutureDue_schedulesReminder() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = System.currentTimeMillis() + 60 * minute

        val id = repository.addTask(
            TaskDraft(title = "开会", dueAt = dueAt, remindOffsetMin = 10)
        )!!

        assertEquals(listOf(id), scheduler.scheduledTaskIds)
        assertEquals(dueAt, scheduler.lastScheduledDueAt)
    }

    @Test
    fun addTask_withPastDue_marksRemindStateMissed() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "过期任务", dueAt = System.currentTimeMillis() - minute)
        )!!

        assertEquals(Task.REMIND_MISSED, repository.getTask(id)!!.remindState)
    }

    @Test
    fun updateTask_reschedulesWithNewDueTime() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        scheduler.clear()
        val newDueAt = System.currentTimeMillis() + 120 * minute

        repository.updateTask(TaskDraft(id = id, title = "任务", dueAt = newDueAt))

        assertEquals(newDueAt, scheduler.lastScheduledDueAt)
    }

    @Test
    fun toggleTask_toCompleted_cancelsReminder() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        scheduler.clear()

        repository.toggleTask(id)

        assertTrue(scheduler.cancelledTaskIds.contains(id))
        assertEquals(0, scheduler.scheduledTaskIds.size)
    }

    @Test
    fun deleteTask_cancelsReminder() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        scheduler.clear()

        repository.deleteTask(id)

        assertTrue(scheduler.cancelledTaskIds.contains(id))
    }

    @Test
    fun restoreTask_reschedulesReminder() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        repository.deleteTask(id)
        scheduler.clear()

        repository.restoreTask(id)

        assertEquals(listOf(id), scheduler.scheduledTaskIds)
    }

    @Test
    fun rescheduleUpcomingReminders_onlySchedulesActiveTasksWithinWindow() = runBlocking {
        repository.seedIfEmpty()
        val soon = repository.addTask(
            TaskDraft(title = "一小时内", dueAt = System.currentTimeMillis() + 60 * minute)
        )!!
        repository.addTask(
            TaskDraft(title = "三天后", dueAt = System.currentTimeMillis() + 72 * 60 * minute)
        )
        val completed = repository.addTask(
            TaskDraft(title = "已完成", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        repository.toggleTask(completed)
        scheduler.clear()

        repository.rescheduleUpcomingReminders()

        assertEquals(listOf(soon), scheduler.scheduledTaskIds)
    }

    @Test
    fun rescheduleUpcomingReminders_doesNotTouchAlreadyRemindedTasks() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(
                title = "已提醒",
                dueAt = System.currentTimeMillis() + 30 * minute,
                remindOffsetMin = 10,
            )
        )!!
        // 提醒已经发出：状态为「已提醒」。
        repository.consumeReminder(id)
        scheduler.clear()

        repository.rescheduleUpcomingReminders()

        // 巡检不重排已提醒任务，也不能把「已提醒」降级成「已错过」（BR-3.6/3.7）。
        assertEquals(Task.REMIND_DONE, repository.getTask(id)!!.remindState)
        assertTrue(scheduler.scheduledTaskIds.isEmpty())
    }

    @Test
    fun consumeReminder_marksDoneAndWritesHistoryOnce() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!

        val first = repository.consumeReminder(id)

        assertNotNull(first)
        assertEquals(Task.REMIND_DONE, repository.getTask(id)!!.remindState)
        val history = db.taskHistoryDao().observeForTask(id).first()
        assertTrue(history.any { it.changeType == "remind" })
        // 同一个闹钟重复回调时不重复通知
        assertNull(repository.consumeReminder(id))
    }

    @Test
    fun consumeReminder_forCompletedTask_returnsNull() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        repository.toggleTask(id)

        assertNull(repository.consumeReminder(id))
    }

    @Test
    fun completeTask_marksCompletedAndCancelsReminder() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        scheduler.clear()

        assertTrue(repository.completeTask(id))

        val task = repository.getTask(id)!!
        assertEquals(TaskStatus.COMPLETED, task.status)
        assertNotNull(task.completedAt)
        assertTrue(scheduler.cancelledTaskIds.contains(id))
        // 已完成的任务再点「完成」不会被重开
        assertFalse(repository.completeTask(id))
        assertEquals(TaskStatus.COMPLETED, repository.getTask(id)!!.status)
    }

    @Test
    fun snoozeTask_resetsRemindStateSchedulesTenMinutesLaterAndWritesHistory() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        // 模拟提醒已经发出（状态变为已提醒）
        repository.consumeReminder(id)
        scheduler.clear()
        val before = System.currentTimeMillis()

        assertTrue(repository.snoozeTask(id))

        assertEquals(Task.REMIND_NOT_REMINDED, repository.getTask(id)!!.remindState)
        val (snoozedTaskId, triggerAt) = scheduler.scheduledAt.single()
        assertEquals(id, snoozedTaskId)
        assertTrue(triggerAt >= before + 10 * minute)
        val history = db.taskHistoryDao().observeForTask(id).first()
        assertTrue(history.any { it.changeType == "snooze" && it.remark == "稍后 10 分钟" })
    }

    @Test
    fun snoozeTask_forCompletedTask_returnsFalse() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 30 * minute)
        )!!
        repository.completeTask(id)

        assertFalse(repository.snoozeTask(id))
        assertTrue(scheduler.scheduledAt.isEmpty())
    }

    /** 记录调用情况的假调度器；触发时刻复用真实计算逻辑。 */
    private class FakeReminderScheduler : ReminderScheduler {

        val scheduledTaskIds = mutableListOf<Long>()
        val cancelledTaskIds = mutableListOf<Long>()

        /** scheduleAt 的记录：任务 id 与目标触发时刻。 */
        val scheduledAt = mutableListOf<Pair<Long, Long>>()
        var lastScheduledDueAt: Long? = null

        override fun schedule(task: Task, defaultOffsetMin: Int): ReminderTime.Result {
            scheduledTaskIds += task.id
            lastScheduledDueAt = task.dueAt
            return ReminderTime.compute(
                dueAt = task.dueAt,
                taskOffsetMin = task.remindOffsetMin,
                defaultOffsetMin = defaultOffsetMin,
                nowMillis = System.currentTimeMillis(),
            )
        }

        override fun scheduleAt(taskId: Long, triggerAt: Long) {
            scheduledAt += taskId to triggerAt
        }

        override fun cancel(taskId: Long) {
            cancelledTaskIds += taskId
        }

        fun clear() {
            scheduledTaskIds.clear()
            cancelledTaskIds.clear()
            scheduledAt.clear()
            lastScheduledDueAt = null
        }
    }
}
