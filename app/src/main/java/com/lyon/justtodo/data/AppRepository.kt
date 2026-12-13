package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.data.local.entity.SettingEntity
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.reminder.ReminderScheduler
import com.lyon.justtodo.domain.reminder.ReminderTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 任务读写入口（data 层）。
 *
 * 所有写操作都走 DAO 里的事务方法，保证「任务变更 + 历史记录」原子生效；
 * UI 层只拿到领域模型 [Task] / [Category]，不接触 Room 实体。
 *
 * @param reminderScheduler 任务提醒调度器；传 null 时只做数据读写，
 *   单元测试和纯数据场景不需要依赖 Android 闹钟服务。
 */
class AppRepository(
    database: AppDatabase,
    private val reminderScheduler: ReminderScheduler? = null,
) {

    private val taskDao = database.taskDao()
    private val categoryDao = database.categoryDao()
    private val settingDao = database.settingDao()

    /** 观察首页任务列表（未删除），按首页默认顺序排序。 */
    fun observeTasks(): Flow<List<Task>> =
        taskDao.observeTasks().map { entities -> entities.map { it.toDomain() } }

    /** 按 id 读取单条任务；已软删除的任务对界面不可见。 */
    suspend fun getTask(id: Long): Task? =
        taskDao.getById(id)?.takeIf { it.isDeleted == 0 }?.toDomain()

    /** 读取全部分类，供编辑页的分类选择器使用。 */
    suspend fun getCategories(): List<Category> =
        categoryDao.getAll().map { it.toDomain() }

    /** 观察可见分类，供首页列表显示分类标签；数据库变化时自动刷新。 */
    fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeVisible().map { entities -> entities.map { it.toDomain() } }

    /**
     * 新建任务（完整表单）。
     *
     * 标题去空白后为空则忽略；超过 50 字自动截断（表 6-2 约束）。
     * 分类 id 为 0 时挂到默认分类，保证任何入口都能建出合法任务。
     *
     * @return 新任务 id；标题为空时返回 null
     */
    suspend fun addTask(draft: TaskDraft): Long? {
        val text = draft.title.trim().take(MAX_TITLE_LENGTH)
        if (text.isEmpty()) return null
        val now = System.currentTimeMillis()
        val categoryId = if (draft.categoryId > 0) {
            draft.categoryId
        } else {
            ensureDefaultCategoryId(now)
        }
        val id = taskDao.createWithHistory(
            TaskEntity(
                title = text,
                note = draft.note?.take(MAX_NOTE_LENGTH),
                categoryId = categoryId,
                dueAt = draft.dueAt,
                remindOffsetMin = draft.remindOffsetMin,
                priority = draft.priority,
                status = TaskStatus.NOT_STARTED,
                createdAt = now,
                updatedAt = now,
            ),
            now,
        )
        refreshReminder(id)
        return id
    }

    /**
     * 快速新建：只填标题，其余字段使用默认值。
     * 对应首页底部的快速输入栏。
     */
    suspend fun addTask(title: String) {
        addTask(TaskDraft(title = title))
    }

    /**
     * 编辑已有任务。
     *
     * @return true 表示保存成功；任务不存在、已删除或标题为空时返回 false
     */
    suspend fun updateTask(draft: TaskDraft): Boolean {
        val id = draft.id ?: return false
        val text = draft.title.trim().take(MAX_TITLE_LENGTH)
        if (text.isEmpty()) return false
        val now = System.currentTimeMillis()
        val categoryId = if (draft.categoryId > 0) {
            draft.categoryId
        } else {
            ensureDefaultCategoryId(now)
        }
        val updated = taskDao.updateWithHistory(
            id = id,
            title = text,
            note = draft.note?.take(MAX_NOTE_LENGTH),
            categoryId = categoryId,
            dueAt = draft.dueAt,
            remindOffsetMin = draft.remindOffsetMin,
            priority = draft.priority,
            now = now,
        )
        if (updated) refreshReminder(id)
        return updated
    }

    /** 勾选／取消勾选任务，并记录状态变更历史。 */
    suspend fun toggleTask(id: Long) {
        taskDao.toggleStatusWithHistory(id, System.currentTimeMillis())
        // 完成后取消提醒；重开时按最新时间重新登记。
        refreshReminder(id)
    }

    /** 软删除任务，并记录删除历史。 */
    suspend fun deleteTask(id: Long) {
        taskDao.softDeleteWithHistory(id, System.currentTimeMillis())
        reminderScheduler?.cancel(id)
    }

    /** 撤销软删除，并记录恢复历史。 */
    suspend fun restoreTask(id: Long): Boolean {
        val restored = taskDao.restoreWithHistory(id, System.currentTimeMillis())
        if (restored) refreshReminder(id)
        return restored
    }

    /**
     * 把任务标记为已完成（用于通知/弹窗上的「完成」按钮）。
     *
     * 与 [toggleTask] 不同：已经完成的任务不会被重开。
     *
     * @return true 表示本次确实完成了任务
     */
    suspend fun completeTask(id: Long): Boolean {
        val completed = taskDao.markCompletedWithHistory(id, System.currentTimeMillis())
        if (completed) reminderScheduler?.cancel(id)
        return completed
    }

    /**
     * 稍后提醒：把提醒推迟 [delayMillis]（默认 10 分钟）并写 snooze 历史。
     *
     * @return true 表示已重新排好提醒
     */
    suspend fun snoozeTask(id: Long, delayMillis: Long = SNOOZE_DELAY_MILLIS): Boolean {
        val scheduler = reminderScheduler ?: return false
        val now = System.currentTimeMillis()
        if (!taskDao.snoozeWithHistory(id, now, SNOOZE_REMARK)) return false
        scheduler.scheduleAt(id, now + delayMillis)
        return true
    }

    /**
     * 闹钟到点后领取一次提醒。
     *
     * @return 需要展示通知的任务；任务已删除、已完成或已提醒过时返回 null
     */
    suspend fun consumeReminder(id: Long): Task? =
        taskDao.consumeReminderWithHistory(id, System.currentTimeMillis())?.toDomain()

    /**
     * 启动／开机巡检：补排未来 48 小时内到期的提醒（BR-3.7）。
     *
     * 设备重启或应用被杀后系统可能丢失闹钟，统一在这里重建。
     */
    suspend fun rescheduleUpcomingReminders() {
        if (reminderScheduler == null) return
        val until = System.currentTimeMillis() + RESCHEDULE_WINDOW_MILLIS
        taskDao.getActiveTasksDueBefore(until).forEach { refreshReminder(it.id) }
    }

    /**
     * 按任务最新数据登记提醒，并把提醒状态同步到数据库：
     * - 算出未来时刻：清除旧的「已提醒／已错过」标记，允许再次提醒；
     * - 算出的时刻已过：标记为「已错过」，不补排闹钟。
     */
    private suspend fun refreshReminder(taskId: Long) {
        val scheduler = reminderScheduler ?: return
        val task = getTask(taskId)
        if (task == null || task.isCompleted) {
            scheduler.cancel(taskId)
            return
        }

        val now = System.currentTimeMillis()
        when (scheduler.schedule(task, getDefaultRemindOffsetMin())) {
            is ReminderTime.Result.Scheduled -> {
                if (task.remindState != Task.REMIND_NOT_REMINDED) {
                    taskDao.updateRemindState(taskId, Task.REMIND_NOT_REMINDED, now)
                }
            }

            ReminderTime.Result.Missed -> {
                // 只把「从未提醒过」的任务标记为已错过；
                // 已经提醒过的任务保持「已提醒」，编辑标题等操作不能把它降级（BR-3.6/3.7）。
                if (task.remindState == Task.REMIND_NOT_REMINDED) {
                    taskDao.updateRemindState(taskId, Task.REMIND_MISSED, now)
                }
            }

            ReminderTime.Result.NoDueTime -> Unit
        }
    }

    /** 读取设置里的默认提醒提前量（分钟）；未设置时按 0 处理。 */
    suspend fun getDefaultRemindOffsetMin(): Int =
        settingDao.getValue(KEY_DEFAULT_REMIND_OFFSET)?.toIntOrNull() ?: 0

    /**
     * 首次安装时写入内置分类与默认设置。
     *
     * 用分类表是否为空判断「首次」，这样用户删光任务后不会再次生成示例数据；
     * 分类写入使用 IGNORE 冲突策略，重复调用也安全。
     */
    suspend fun seedIfEmpty() {
        if (categoryDao.count() > 0) return
        val now = System.currentTimeMillis()
        categoryDao.insertAll(
            listOf(
                CategoryEntity(
                    name = "工作",
                    color = CATEGORY_COLOR_WORK,
                    sortOrder = 0,
                    isBuiltin = 1,
                    createdAt = now,
                ),
                CategoryEntity(
                    name = "学习",
                    color = CATEGORY_COLOR_STUDY,
                    sortOrder = 1,
                    isBuiltin = 1,
                    createdAt = now,
                ),
                CategoryEntity(
                    name = "生活",
                    color = CATEGORY_COLOR_LIFE,
                    sortOrder = 2,
                    isBuiltin = 1,
                    createdAt = now,
                ),
            )
        )
        settingDao.putAll(
            listOf(
                SettingEntity(KEY_DEFAULT_REMIND_OFFSET, "0"),
                SettingEntity(KEY_NOTIFICATION_ENABLED, "true"),
                SettingEntity(KEY_THEME, "system"),
            )
        )
    }

    /**
     * 是否已经在首次进入时申请过通知权限。
     *
     * 用 setting 表的键值对持久化，跨进程重启仍然有效；
     * 没有记录时返回 false，表示「还没申请过」，不能据此判断用户拒绝过。
     */
    suspend fun wasNotificationPermissionAsked(): Boolean =
        settingDao.getValue(KEY_NOTIFICATION_PERMISSION_ASKED) == VALUE_TRUE

    /**
     * 记录「已经申请过通知权限」。
     *
     * 在弹出申请说明、真正拉起系统授权框之前调用：
     * 即使用户在系统弹窗途中杀掉进程，下一次冷启动也不会再问一遍（BR-3.8）。
     */
    suspend fun markNotificationPermissionAsked() {
        settingDao.put(SettingEntity(KEY_NOTIFICATION_PERMISSION_ASKED, VALUE_TRUE))
    }

    /**
     * 是否已经提示过「闹钟和提醒」特殊权限。
     *
     * 该权限无法由 App 直接弹出系统授权框，只能跳转系统设置；
     * 用 setting 表记录「提示过」，保证每次安装最多引导一次。
     */
    suspend fun wasExactAlarmPermissionAsked(): Boolean =
        settingDao.getValue(KEY_EXACT_ALARM_PERMISSION_ASKED) == VALUE_TRUE

    /** 记录已经引导过「闹钟和提醒」权限。 */
    suspend fun markExactAlarmPermissionAsked() {
        settingDao.put(SettingEntity(KEY_EXACT_ALARM_PERMISSION_ASKED, VALUE_TRUE))
    }

    /**
     * 取默认分类 id；若种子数据还没写入完成（极端并发），兜底插入一个默认分类。
     */
    private suspend fun ensureDefaultCategoryId(now: Long): Long {
        categoryDao.getAll().firstOrNull()?.let { return it.id }
        categoryDao.insert(
            CategoryEntity(
                name = DEFAULT_CATEGORY_NAME,
                color = CATEGORY_COLOR_WORK,
                sortOrder = 0,
                isBuiltin = 1,
                createdAt = now,
            )
        )
        return categoryDao.getAll().first().id
    }

    /** Room 实体 → 领域模型，隔离数据层实现细节。 */
    private fun TaskEntity.toDomain(): Task = Task(
        id = id,
        title = title,
        note = note,
        status = status,
        priority = priority,
        dueAt = dueAt,
        remindOffsetMin = remindOffsetMin,
        remindState = remindState,
        categoryId = categoryId,
        completedAt = completedAt,
        repeatRule = repeatRule,
        repeatParentId = repeatParentId,
        version = version,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    /** Room 实体 → 分类领域模型。 */
    private fun CategoryEntity.toDomain(): Category = Category(
        id = id,
        name = name,
        color = color,
        sortOrder = sortOrder,
        isBuiltin = isBuiltin == 1,
    )

    companion object {
        /** 标题最大长度，对应表 6-2 的 1～50 字约束。 */
        private const val MAX_TITLE_LENGTH = 50

        /** 备注最大长度，对应表 6-2 的 ≤ 500 字约束。 */
        private const val MAX_NOTE_LENGTH = 500

        private const val DEFAULT_CATEGORY_NAME = "工作"

        private const val CATEGORY_COLOR_WORK = 0xFF5B5BD6.toInt()
        private const val CATEGORY_COLOR_STUDY = 0xFF8E6CF0.toInt()
        private const val CATEGORY_COLOR_LIFE = 0xFFFF8FB1.toInt()

        private const val KEY_DEFAULT_REMIND_OFFSET = "default_remind_offset"
        private const val KEY_NOTIFICATION_ENABLED = "notification_enabled"
        private const val KEY_THEME = "theme"

        /** 记录「首次进入时是否已经主动申请过通知权限」，与用户可配置的通知开关无关。 */
        private const val KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked"

        /** 记录「是否已经引导过精确闹钟（闹钟和提醒）权限」。 */
        private const val KEY_EXACT_ALARM_PERMISSION_ASKED = "exact_alarm_permission_asked"
        private const val VALUE_TRUE = "true"

        /** 启动巡检只补排未来 48 小时内的提醒（BR-3.7）。 */
        private const val RESCHEDULE_WINDOW_MILLIS = 48 * 60 * 60 * 1000L

        /** 「稍后提醒」默认推迟 10 分钟（AC-3.7）。 */
        private const val SNOOZE_DELAY_MILLIS = 10 * 60 * 1000L

        /** 稍后提醒写入历史时的备注文案。 */
        private const val SNOOZE_REMARK = "稍后 10 分钟"
    }
}
