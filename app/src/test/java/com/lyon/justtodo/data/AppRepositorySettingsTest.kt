package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.data.local.entity.SettingEntity
import com.lyon.justtodo.domain.model.AppSettings
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.domain.model.TaskStatsCalculator
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.model.ThemeMode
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
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 设置（SR-1）、清空数据（SR-3）、通知开关与基线数据注入（T03）的仓库测试。
 */
class AppRepositorySettingsTest {

    private lateinit var db: AppDatabase
    private lateinit var scheduler: RecordingScheduler
    private lateinit var repository: AppRepository

    private val minute = 60_000L

    @Before
    fun setUp() {
        db = createTestDatabase()
        scheduler = RecordingScheduler()
        repository = AppRepository(db, scheduler)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun observeSettings_defaultsMatchSrs() = runBlocking {
        repository.seedIfEmpty()

        val settings = repository.observeSettings().first()

        assertEquals(AppSettings.DEFAULT_REMIND_OFFSET_MIN, settings.defaultRemindOffsetMin)
        assertEquals(10, settings.defaultRemindOffsetMin)
        assertTrue(settings.notificationEnabled)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
    }

    @Test
    fun settersUpdateObservedSettings() = runBlocking {
        repository.seedIfEmpty()

        repository.setDefaultRemindOffsetMin(30)
        repository.setNotificationEnabled(false)
        repository.setTheme(ThemeMode.DARK)

        val settings = repository.getSettings()
        assertEquals(30, settings.defaultRemindOffsetMin)
        assertFalse(settings.notificationEnabled)
        assertEquals(ThemeMode.DARK, settings.themeMode)
    }

    @Test
    fun setDefaultRemindOffsetMin_appliesImmediatelyToNewAndExistingDefaultTasks() = runBlocking {
        repository.seedIfEmpty()
        // 已有任务跟随默认提前量：之前排期按 10 分钟。
        val existing = repository.addTask(
            TaskDraft(title = "已有任务", dueAt = System.currentTimeMillis() + 60 * minute)
        )!!
        assertEquals(10, scheduler.lastDefaultOffsetMin)
        scheduler.clear()

        repository.setDefaultRemindOffsetMin(30)

        // 已有跟随默认的任务按新的 30 分钟重新登记。
        assertEquals(listOf(existing), scheduler.scheduledTaskIds)
        assertEquals(30, scheduler.lastDefaultOffsetMin)

        // 新建任务立即使用新的默认值。
        scheduler.clear()
        repository.addTask(
            TaskDraft(title = "新任务", dueAt = System.currentTimeMillis() + 60 * minute)
        )
        assertEquals(30, scheduler.lastDefaultOffsetMin)
        assertEquals(30, repository.getDefaultRemindOffsetMin())
    }

    @Test
    fun setDefaultRemindOffsetMin_doesNotOverrideExplicitTaskOffset() = runBlocking {
        repository.seedIfEmpty()
        repository.addTask(
            TaskDraft(
                title = "显式提前量",
                dueAt = System.currentTimeMillis() + 60 * minute,
                remindOffsetMin = 5,
            )
        )
        scheduler.clear()

        repository.setDefaultRemindOffsetMin(30)

        // 任务自己指定了提前量，不随默认值重排。
        assertTrue(scheduler.scheduledTaskIds.isEmpty())
    }

    @Test
    fun notificationDisabled_cancelsScheduleAndConsume() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = System.currentTimeMillis() + 60 * minute
        val id = repository.addTask(TaskDraft(title = "任务", dueAt = dueAt))!!
        scheduler.clear()

        repository.setNotificationEnabled(false)

        assertTrue(scheduler.cancelledTaskIds.contains(id))
        assertNull(repository.consumeReminder(id))
        assertEquals(Task.REMIND_NOT_REMINDED, repository.getTask(id)!!.remindState)
        // 已关闭时新建任务也不排期。
        scheduler.clear()
        repository.addTask(TaskDraft(title = "关闭后新建", dueAt = dueAt))
        assertTrue(scheduler.scheduledTaskIds.isEmpty())
        // 启动巡检同样跳过。
        repository.rescheduleUpcomingReminders()
        assertTrue(scheduler.scheduledTaskIds.isEmpty())
    }

    @Test
    fun notificationDisabled_snoozeRecordsHistoryButDoesNotSchedule() = runBlocking {
        repository.seedIfEmpty()
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 60 * minute)
        )!!
        repository.setNotificationEnabled(false)
        scheduler.clear()

        assertFalse(repository.snoozeTask(id))

        assertTrue(scheduler.scheduledAt.isEmpty())
        val history = db.taskHistoryDao().observeForTask(id).first()
        assertTrue(history.any { it.changeType == "snooze" })
    }

    @Test
    fun notificationReEnabled_reschedulesActiveTasksButNotCompletedOrAlreadyReminded() = runBlocking {
        repository.seedIfEmpty()
        val dueAt = System.currentTimeMillis() + 60 * minute
        val active = repository.addTask(TaskDraft(title = "未完成", dueAt = dueAt))!!
        val completed = repository.addTask(TaskDraft(title = "已完成", dueAt = dueAt))!!
        repository.completeTask(completed)
        repository.setNotificationEnabled(false)
        scheduler.clear()

        repository.setNotificationEnabled(true)

        assertEquals(listOf(active), scheduler.scheduledTaskIds)
        assertTrue(repository.consumeReminder(active) != null)
    }

    @Test
    fun seedIfEmpty_migratesLegacyZeroOffsetOnce() = runBlocking {
        // 模拟旧版本：已有分类，默认提前量被误写为 0，没有迁移标记。
        db.categoryDao().insert(
            com.lyon.justtodo.data.local.entity.CategoryEntity(
                name = "工作",
                color = 0xFF5B5BD6.toInt(),
                sortOrder = 0,
                isBuiltin = 1,
                createdAt = 0L,
            )
        )
        db.settingDao().put(SettingEntity("default_remind_offset", "0"))

        repository.seedIfEmpty()
        assertEquals(10, repository.getDefaultRemindOffsetMin())

        // 用户随后主动选择 0 分钟，不应该再被迁移改回 10。
        repository.setDefaultRemindOffsetMin(0)
        repository.seedIfEmpty()
        assertEquals(0, repository.getDefaultRemindOffsetMin())
    }

    @Test
    fun seedIfEmpty_keepsNonZeroLegacyOffset() = runBlocking {
        db.categoryDao().insert(
            com.lyon.justtodo.data.local.entity.CategoryEntity(
                name = "工作",
                color = 0xFF5B5BD6.toInt(),
                sortOrder = 0,
                isBuiltin = 1,
                createdAt = 0L,
            )
        )
        db.settingDao().put(SettingEntity("default_remind_offset", "30"))

        repository.seedIfEmpty()

        assertEquals(30, repository.getDefaultRemindOffsetMin())
    }

    @Test
    fun clearAllData_resetsTasksCategoriesSettingsAndCancelsAlarms() = runBlocking {
        repository.seedIfEmpty()
        repository.addCategory("自定义", 0xFF123456.toInt())
        val id = repository.addTask(
            TaskDraft(title = "任务", dueAt = System.currentTimeMillis() + 60 * minute)
        )!!
        repository.setStatus(id, TaskStatus.IN_PROGRESS)
        repository.setDefaultRemindOffsetMin(30)
        repository.setNotificationEnabled(false)
        repository.setTheme(ThemeMode.DARK)
        repository.markNotificationPermissionAsked()
        repository.markExactAlarmPermissionAsked()
        scheduler.clear()

        repository.clearAllData()

        // 任务与历史清空
        assertTrue(repository.observeTasks().first().isEmpty())
        assertTrue(db.taskHistoryDao().observeForTask(id).first().isEmpty())
        // 自定义分类清除，内置分类重建
        assertEquals(
            listOf("工作", "学习", "生活"),
            repository.getCategories().map { it.name },
        )
        assertTrue(repository.getCategories().all { it.isBuiltin })
        // 设置恢复默认
        val settings = repository.getSettings()
        assertEquals(10, settings.defaultRemindOffsetMin)
        assertTrue(settings.notificationEnabled)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        // 所有任务闹钟取消
        assertTrue(scheduler.cancelledTaskIds.contains(id))
        // 权限引导记录保留，避免清空后再次弹首次引导
        assertTrue(repository.wasNotificationPermissionAsked())
        assertTrue(repository.wasExactAlarmPermissionAsked())
    }

    @Test
    fun injectBaselineData_matchesSrsTable6_8AtBaseDate() = runBlocking {
        repository.injectBaselineData()

        val tasks = repository.observeTasks().first()
        assertEquals(10, tasks.size)
        // 默认列表顺序：未完成按到期时间升序（无到期最后），已完成按完成时间倒序。
        assertEquals(
            listOf(
                "买牛奶",
                "提交移动应用实验报告",
                "小组周会（讨论分工）",
                "背 30 个单词",
                "读《Android 编程权威指南》第 8 章",
                "学 Ktor（想法，未定时间）",
                "缴纳话费",
                "整理课程设计文档模板",
                "健身 30 分钟",
                "复习 Compose 状态管理",
            ),
            tasks.map { it.title },
        )

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.of(2026, 12, 9, 15, 0).atZone(zone).toInstant().toEpochMilli()
        val stats = TaskStatsCalculator.calculate(tasks, now, zone)
        assertEquals(4, stats.todayDueCount)
        assertEquals(1, stats.overdueCount)
        assertEquals(6, stats.weekDueCount)
        assertEquals(3, stats.weekCompletedCount)
        assertEquals(50, stats.weekCompletionRatePercent)
    }

    @Test
    fun injectBaselineData_setsCategoryCountsAndPreservesSettings() = runBlocking {
        repository.seedIfEmpty()
        repository.addCategory("自定义", 0xFF123456.toInt())
        repository.addTask("将被清空")
        repository.setDefaultRemindOffsetMin(30)
        repository.setTheme(ThemeMode.DARK)

        repository.injectBaselineData()

        assertEquals(
            listOf("工作", "学习", "生活"),
            repository.getCategories().map { it.name },
        )
        val counts = repository.observeAllCategoriesWithCount().first()
            .associate { it.category.name to it.activeCount }
        assertEquals(1, counts["工作"])
        assertEquals(4, counts["学习"])
        assertEquals(1, counts["生活"])

        // 学习分类共 5 条（含已完成），未完成 4 条。
        val studyId = repository.getCategories().first { it.name == "学习" }.id
        val studyTasks = repository.observeTasksByCategory(studyId).first()
        assertEquals(5, studyTasks.size)
        assertEquals(4, studyTasks.count { it.status != TaskStatus.COMPLETED })
        // 用户设置保留
        assertEquals(30, repository.getDefaultRemindOffsetMin())
        assertEquals(ThemeMode.DARK, repository.getSettings().themeMode)
    }

    @Test
    fun injectBaselineData_writesHistoryTimeline() = runBlocking {
        repository.injectBaselineData()

        val tasks = repository.observeTasks().first()
        val inProgress = tasks.first { it.title == "背 30 个单词" }
        assertEquals(TaskStatus.IN_PROGRESS, inProgress.status)
        assertNotNull(inProgress.dueAt)
        assertEquals(
            listOf("status", "create"),
            repository.observeHistory(inProgress.id).first().map { it.changeType },
        )

        val completed = tasks.first { it.title == "缴纳话费" }
        assertEquals(TaskStatus.COMPLETED, completed.status)
        assertEquals(
            listOf("status", "create"),
            repository.observeHistory(completed.id).first().map { it.changeType },
        )

        val notStarted = tasks.first { it.title == "提交移动应用实验报告" }
        assertEquals(Task.PRIORITY_HIGH, notStarted.priority)
        assertEquals(
            listOf("create"),
            repository.observeHistory(notStarted.id).first().map { it.changeType },
        )
    }

    @Test
    fun injectBaselineData_isRepeatable() = runBlocking {
        repository.injectBaselineData()
        repository.injectBaselineData()

        assertEquals(10, repository.observeTasks().first().size)
        assertEquals(3, repository.getCategories().size)
    }

    /** 记录排期／取消调用与默认提前量的假调度器。 */
    private class RecordingScheduler : ReminderScheduler {
        val scheduledTaskIds = mutableListOf<Long>()
        val cancelledTaskIds = mutableListOf<Long>()
        val scheduledAt = mutableListOf<Pair<Long, Long>>()
        var lastDefaultOffsetMin: Int? = null

        override fun schedule(task: Task, defaultOffsetMin: Int): ReminderTime.Result {
            scheduledTaskIds += task.id
            lastDefaultOffsetMin = defaultOffsetMin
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
            lastDefaultOffsetMin = null
        }
    }
}
