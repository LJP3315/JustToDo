package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskChangeType
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.reminder.ReminderScheduler
import com.lyon.justtodo.domain.reminder.ReminderTime
import java.time.LocalDateTime
import java.time.ZoneId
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
 * 定期任务（EF-1）仓库层测试。
 *
 * 逐条覆盖 SRS 4.5 的验收标准 AC-5.1～AC-5.5：
 * 完成后自动生成下一次并排提醒、每周多选、月底顺延、
 * 模板改期只影响未来实例、「本次及未来」删除保留已完成实例。
 */
class AppRepositoryRepeatTest {

    private lateinit var db: AppDatabase
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var repository: AppRepository

    private val zone: ZoneId = ZoneId.systemDefault()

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

    /** 本地时间 → 毫秒时间戳。 */
    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0,
    ): Long = LocalDateTime.of(year, month, day, hour, minute)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    private suspend fun addRepeating(
        title: String,
        dueAt: Long,
        rule: String,
        remindOffsetMin: Int? = 10,
    ): Long = repository.addTask(
        TaskDraft(
            title = title,
            dueAt = dueAt,
            remindOffsetMin = remindOffsetMin,
            repeatRule = rule,
        )
    )!!

    /** AC-5.1：每天 08:00 的任务，完成后自动生成明天 08:00 的实例并排好提醒。 */
    @Test
    fun completeDailyTask_generatesNextInstanceAndSchedulesReminder() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = at(2027, 3, 1, 8)
        val id = addRepeating("晨读", dueAt, "FREQ=DAILY")

        assertTrue(repository.completeTask(id))

        val instances = repository.observePendingInstances(id).first()
        assertEquals(1, instances.size)
        val next = instances.single()
        assertEquals(at(2027, 3, 2, 8), next.dueAt)
        assertEquals(TaskStatus.NOT_STARTED, next.status)
        assertEquals(id, next.repeatParentId)
        assertEquals("FREQ=DAILY", next.repeatRule)
        // 新实例继承标题与提醒提前量（BR-5.3）
        assertEquals("晨读", next.title)
        assertEquals(10, next.remindOffsetMin)
        // 提醒已排（AC-5.1 / BR-5.6）
        assertTrue(next.id in scheduler.scheduledTaskIds)
        // 完成的任务本身取消闹钟
        assertTrue(id in scheduler.cancelledTaskIds)
        // 历史：源任务有 repeat 记录，新实例有 create 记录
        val sourceHistory = repository.observeHistory(id).first()
        assertTrue(sourceHistory.any { it.changeType == TaskChangeType.REPEAT })
        val instanceHistory = repository.observeHistory(next.id).first()
        assertEquals(TaskChangeType.CREATE, instanceHistory.single().changeType)
    }

    /** BR-5.4：提醒发出与完成两条路径先后触发时，只生成一条下一次实例。 */
    @Test
    fun reminderThenComplete_generatesNextOnlyOnce() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = System.currentTimeMillis() - 60_000L
        val id = addRepeating("喝水", dueAt, "FREQ=DAILY")

        repository.consumeReminder(id)
        repository.completeTask(id)

        val instances = repository.observePendingInstances(id).first()
        assertEquals(1, instances.size)
    }

    /** AC-5.2：每周一、周三重复，从周四算起下一次是下周一。 */
    @Test
    fun completeWeeklyTask_usesSelectedWeekdays() = runBlocking {
        repository.seedIfEmpty()
        // 2027-03-04 是星期四
        val dueAt = at(2027, 3, 4, 9)
        val id = addRepeating("组会", dueAt, "FREQ=WEEKLY;BYDAY=MO,WE")

        assertTrue(repository.completeTask(id))

        val next = repository.observePendingInstances(id).first().single()
        assertEquals(at(2027, 3, 8, 9), next.dueAt) // 下周一
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE", next.repeatRule)
    }

    /** AC-5.3：每月 31 日，平年 2 月顺延到 28 日。 */
    @Test
    fun completeMonthlyTask_clampsToShortMonthEnd() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = at(2027, 1, 31, 20)
        val id = addRepeating("交房租", dueAt, "FREQ=MONTHLY;BYMONTHDAY=31")

        assertTrue(repository.completeTask(id))

        val next = repository.observePendingInstances(id).first().single()
        assertEquals(at(2027, 2, 28, 20), next.dueAt)
    }

    /** AC-5.4：修改模板到期时间后，尚未完成的未来实例跟随改期，已完成实例不动。 */
    @Test
    fun updateTemplate_retimesFutureInstanceOnly() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = at(2027, 3, 1, 8)
        val id = addRepeating("晨跑", dueAt, "FREQ=DAILY")
        repository.completeTask(id)
        val generated = repository.observePendingInstances(id).first().single()
        assertEquals(at(2027, 3, 2, 8), generated.dueAt)

        // 模板改到 07:00
        val newDueAt = at(2027, 3, 1, 7)
        assertTrue(
            repository.updateTask(
                TaskDraft(id = id, title = "晨跑", dueAt = newDueAt, repeatRule = "FREQ=DAILY")
            )
        )

        val afterEdit = repository.observePendingInstances(id).first().single()
        assertEquals(generated.id, afterEdit.id)
        assertEquals(at(2027, 3, 2, 7), afterEdit.dueAt)
        // 模板本身保持已完成，完成记录不受编辑影响
        assertEquals(TaskStatus.COMPLETED, repository.getTask(id)!!.status)
    }

    /** BR-5.5：删除「本次及未来」会删掉未完成实例，已完成的实例保留。 */
    @Test
    fun deleteWithFuture_keepsCompletedInstances() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = at(2027, 3, 1, 8)
        val id = addRepeating("吃药", dueAt, "FREQ=DAILY")
        repository.completeTask(id) // 生成 3-02
        val second = repository.observePendingInstances(id).first().single()
        repository.completeTask(second.id) // 生成 3-03
        val third = repository.observePendingInstances(id).first().single()

        val deleted = repository.deleteTaskWithFutureInstances(third.id)

        assertEquals(listOf(third.id), deleted)
        assertNull(repository.getTask(third.id))
        // 两条已完成的实例仍在（历史保留）
        assertNotNull(repository.getTask(id))
        assertNotNull(repository.getTask(second.id))
        assertEquals(TaskStatus.COMPLETED, repository.getTask(second.id)!!.status)
        // 删除后不再生成
        assertTrue(repository.observePendingInstances(id).first().isEmpty())
        // 闹钟已取消
        assertTrue(third.id in scheduler.cancelledTaskIds)
    }

    /** BR-5.5：选择「仅本次」后，启动巡检不能把这一条重新生成出来。 */
    @Test
    fun deleteThisInstanceOnly_isNotResurrectedByCatchUp() = runBlocking {
        repository.seedIfEmpty()
        val pastDue = System.currentTimeMillis() - 60_000L
        val id = addRepeating("过期任务", pastDue, "FREQ=DAILY")
        // 先删掉当前实例（仅本次），再模拟启动巡检
        repository.deleteTask(id)

        repository.rescheduleUpcomingReminders()

        assertNull(repository.getTask(id))
        assertTrue(repository.observePendingInstances(id).first().isEmpty())
    }

    /** endRepeat：结束后整个系列不再生成下一次，现存的未来实例保留。 */
    @Test
    fun endRepeat_stopsFurtherGeneration_butKeepsInstances() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = at(2027, 3, 1, 8)
        val id = addRepeating("早操", dueAt, "FREQ=DAILY")
        repository.completeTask(id)
        val next = repository.observePendingInstances(id).first().single()

        assertTrue(repository.endRepeat(id))

        // 整个系列规则被清空
        assertNull(repository.getTask(id)!!.repeatRule)
        assertNull(repository.getTask(next.id)!!.repeatRule)
        // 实例本身还在，且仍未完成
        assertEquals(TaskStatus.NOT_STARTED, repository.getTask(next.id)!!.status)
        // 再完成它也不会生成下下条
        repository.completeTask(next.id)
        assertTrue(repository.observePendingInstances(id).first().isEmpty())
        // 写入了结束重复历史
        val history = repository.observeHistory(id).first()
        assertTrue(history.any { it.changeType == TaskChangeType.REPEAT_END })
    }

    /** BR-5.4：启动巡检为已逾期的定期任务补生成一次，且每个系列最多补 1 条。 */
    @Test
    fun catchUp_generatesAtMostOneInstancePerSeries() = runBlocking {
        repository.seedIfEmpty()
        // 三天前到期，若按天无限补会生成多条
        val dueAt = System.currentTimeMillis() - 3 * 24 * 60 * 60 * 1000L
        val id = addRepeating("补打卡", dueAt, "FREQ=DAILY")

        repository.rescheduleUpcomingReminders()

        val instances = repository.observePendingInstances(id).first()
        assertTrue("每个系列最多补 1 条，实际 ${instances.size}", instances.size <= 1)
    }

    /** 通知开关只影响提醒，不影响任务循环：关闭时启动巡检仍然补生成下一次实例。 */
    @Test
    fun catchUp_worksEvenWhenNotificationsDisabled() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = System.currentTimeMillis() - 60_000L
        val id = addRepeating("每日站会", dueAt, "FREQ=DAILY")
        repository.setNotificationEnabled(false)
        scheduler.clear()

        repository.rescheduleUpcomingReminders()

        val instances = repository.observePendingInstances(id).first()
        assertEquals(1, instances.size)
        // 但不会排闹钟
        assertFalse(instances.single().id in scheduler.scheduledTaskIds)
    }

    /** 编辑页把重复改回「不重复」后，保存即停止后续生成（规则为 null 不落库副本）。 */
    @Test
    fun updateTask_clearingRule_stopsGeneration() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = at(2027, 3, 1, 8)
        val id = addRepeating("散步", dueAt, "FREQ=DAILY")

        assertTrue(
            repository.updateTask(
                TaskDraft(id = id, title = "散步", dueAt = dueAt, repeatRule = null)
            )
        )
        assertNull(repository.getTask(id)!!.repeatRule)

        repository.completeTask(id)
        assertTrue(repository.observePendingInstances(id).first().isEmpty())
    }

    /** 没有到期时间的任务不保存重复规则（无法推算下一次）。 */
    @Test
    fun addTask_withoutDueDate_ignoresRepeatRule() = runBlocking {
        repository.seedIfEmpty()

        val id = repository.addTask(
            TaskDraft(title = "想法", dueAt = null, repeatRule = "FREQ=DAILY")
        )!!

        assertNull(repository.getTask(id)!!.repeatRule)
    }

    private class FakeReminderScheduler : ReminderScheduler {
        val scheduledTaskIds = mutableListOf<Long>()
        val cancelledTaskIds = mutableListOf<Long>()

        override fun schedule(task: Task, defaultOffsetMin: Int): ReminderTime.Result {
            scheduledTaskIds += task.id
            return ReminderTime.compute(
                dueAt = task.dueAt,
                taskOffsetMin = task.remindOffsetMin,
                defaultOffsetMin = defaultOffsetMin,
                nowMillis = System.currentTimeMillis(),
            )
        }

        override fun scheduleAt(taskId: Long, triggerAt: Long) = Unit

        override fun cancel(taskId: Long) {
            cancelledTaskIds += taskId
        }

        fun clear() {
            scheduledTaskIds.clear()
            cancelledTaskIds.clear()
        }
    }
}
