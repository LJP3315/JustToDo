package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.data.local.entity.CategoryWithCountRow
import com.lyon.justtodo.data.local.entity.SettingEntity
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.data.local.entity.TaskHistoryEntity
import com.lyon.justtodo.domain.model.AppSettings
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.CategoryCount
import com.lyon.justtodo.domain.model.CategoryResult
import com.lyon.justtodo.domain.model.CategoryRules
import com.lyon.justtodo.domain.model.RepeatRule
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.domain.model.TaskHistory
import com.lyon.justtodo.domain.model.TaskStats
import com.lyon.justtodo.domain.model.TaskStatsCalculator
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.model.ThemeMode
import com.lyon.justtodo.domain.reminder.ReminderScheduler
import com.lyon.justtodo.domain.reminder.ReminderTime
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    private val taskHistoryDao = database.taskHistoryDao()
    private val categoryDao = database.categoryDao()
    private val settingDao = database.settingDao()

    /** 观察首页任务列表（未删除），按首页默认顺序排序。 */
    fun observeTasks(): Flow<List<Task>> =
        taskDao.observeTasks().map { entities -> entities.map { it.toDomain() } }

    /**
     * 观察指定分类下的任务（T23），排序与首页一致；数据库变化时自动刷新。
     */
    fun observeTasksByCategory(categoryId: Long): Flow<List<Task>> =
        taskDao.observeTasksByCategory(categoryId).map { entities -> entities.map { it.toDomain() } }

    /** 按 id 读取单条任务；已软删除的任务对界面不可见。 */
    suspend fun getTask(id: Long): Task? =
        taskDao.getById(id)?.takeIf { it.isDeleted == 0 }?.toDomain()

    /**
     * 观察单条任务，供任务详情页展示与状态切换后实时刷新。
     * 任务不存在或已软删除时发射 null。
     */
    fun observeTask(taskId: Long): Flow<Task?> =
        taskDao.observeById(taskId).map { entity ->
            entity?.takeIf { it.isDeleted == 0 }?.toDomain()
        }

    /** 观察某任务的历史时间线（按变更时间倒序，最新的在前）。 */
    fun observeHistory(taskId: Long): Flow<List<TaskHistory>> =
        taskHistoryDao.observeForTask(taskId).map { list -> list.map { it.toDomain() } }

    /**
     * 观察同一系列里尚未完成的实例（EF-1），按到期时间升序。
     *
     * @param seriesId 系列模板 id（模板的 id，或其 repeat_parent_id）
     */
    fun observePendingInstances(seriesId: Long): Flow<List<Task>> =
        taskDao.observePendingInstances(seriesId).map { list -> list.map { it.toDomain() } }

    /**
     * 观察首页统计数据（T43）：任务变化时实时重算，不落库。
     *
     * @param nowProvider 当前时间来源；测试可注入固定时间
     */
    fun observeTaskStats(nowProvider: () -> Long = System::currentTimeMillis): Flow<TaskStats> =
        observeTasks().map { tasks -> TaskStatsCalculator.calculate(tasks, nowProvider()) }

    /** 读取全部分类，供编辑页的分类选择器使用。 */
    suspend fun getCategories(): List<Category> =
        categoryDao.getAll().map { it.toDomain() }

    /** 观察可见分类，供首页列表显示分类标签；数据库变化时自动刷新。 */
    fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeVisible().map { entities -> entities.map { it.toDomain() } }

    /**
     * 观察全部分类（含隐藏分类），供任务卡片标签映射使用。
     * 隐藏只影响筛选条展示，不改变任务归属（BR-2.5）。
     */
    fun observeAllCategories(): Flow<List<Category>> =
        categoryDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    /**
     * 观察筛选条可见分类及其任务计数（BR-2.4）。
     * 角标取未完成数，与按该分类筛选后的未完成任务条数一致。
     */
    fun observeCategoriesWithCount(): Flow<List<CategoryCount>> =
        categoryDao.observeVisibleWithCount().map { rows -> rows.map { it.toDomain() } }

    /** 观察全部分类及其任务计数，供分类管理页（P4）使用。 */
    fun observeAllCategoriesWithCount(): Flow<List<CategoryCount>> =
        categoryDao.observeAllWithCount().map { rows -> rows.map { it.toDomain() } }

    /**
     * 新建自定义分类（BR-2.2）。
     *
     * 名称去掉首尾空格后需为 1～10 字且不与已有分类重名；
     * 新分类排在列表末尾。
     */
    suspend fun addCategory(name: String, color: Int): CategoryResult {
        val trimmed = name.trim()
        validateNewCategoryName(trimmed)?.let { return CategoryResult.Error(it) }
        if (categoryDao.getByName(trimmed) != null) {
            return CategoryResult.Error(MSG_DUPLICATE_CATEGORY)
        }
        val now = System.currentTimeMillis()
        val id = categoryDao.insert(
            CategoryEntity(
                name = trimmed,
                color = color,
                sortOrder = categoryDao.maxSortOrder() + 1,
                isBuiltin = 0,
                createdAt = now,
            )
        )
        return if (id > 0) CategoryResult.Success else CategoryResult.Error(MSG_DUPLICATE_CATEGORY)
    }

    /**
     * 修改分类名称与颜色。
     *
     * 内置分类可改色但不可改名（BR-2.1）；自定义分类名称校验同 [addCategory]。
     */
    suspend fun updateCategory(id: Long, name: String, color: Int): CategoryResult {
        val existing = categoryDao.getById(id)
            ?: return CategoryResult.Error(MSG_CATEGORY_NOT_FOUND)
        val trimmed = name.trim()
        if (existing.isBuiltin == 1 && trimmed != existing.name) {
            return CategoryResult.Error(MSG_BUILTIN_READONLY_NAME)
        }
        if (trimmed != existing.name) {
            validateNewCategoryName(trimmed)?.let { return CategoryResult.Error(it) }
            val duplicate = categoryDao.getByName(trimmed)
            if (duplicate != null && duplicate.id != id) {
                return CategoryResult.Error(MSG_DUPLICATE_CATEGORY)
            }
            categoryDao.updateNameAndColor(id, trimmed, color)
        } else {
            categoryDao.updateColor(id, color)
        }
        return CategoryResult.Success
    }

    /**
     * 删除自定义分类，并在同一事务内把其任务迁移到兜底分类「其他」（BR-2.3）。
     *
     * 内置分类与「其他」不可删除；只剩最后一个分类时也禁止删除。
     */
    suspend fun deleteCategory(id: Long): CategoryResult {
        val existing = categoryDao.getById(id)
            ?: return CategoryResult.Error(MSG_CATEGORY_NOT_FOUND)
        if (existing.name == CategoryRules.FALLBACK_NAME) {
            return CategoryResult.Error(MSG_FALLBACK_UNDELETABLE)
        }
        if (existing.isBuiltin == 1) {
            return CategoryResult.Error(MSG_BUILTIN_UNDELETABLE)
        }
        if (categoryDao.count() <= 1) {
            return CategoryResult.Error(MSG_LAST_CATEGORY)
        }
        val moved = categoryDao.deleteCategoryWithMigration(
            categoryId = id,
            fallbackName = CategoryRules.FALLBACK_NAME,
            fallbackColor = CategoryRules.FALLBACK_COLOR,
            now = System.currentTimeMillis(),
        )
        return if (moved != null) CategoryResult.Success else CategoryResult.Error(MSG_CATEGORY_DELETE_FAILED)
    }

    /**
     * 上移／下移分类，调整筛选条与管理页顺序（BR-2.1 / FR-2）。
     *
     * @return true 表示顺序发生了变化
     */
    suspend fun moveCategory(id: Long, moveUp: Boolean): Boolean =
        categoryDao.moveCategory(id, moveUp)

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
                // 没有到期时间的任务无法推算后续实例，规则对它没有意义（EF-1）。
                repeatRule = draft.repeatRule?.takeIf { draft.dueAt != null },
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
        val repeatRule = draft.repeatRule?.takeIf { draft.dueAt != null }
        val before = taskDao.getById(id)
        val updated = taskDao.updateWithHistory(
            id = id,
            title = text,
            note = draft.note?.take(MAX_NOTE_LENGTH),
            categoryId = categoryId,
            dueAt = draft.dueAt,
            remindOffsetMin = draft.remindOffsetMin,
            priority = draft.priority,
            repeatRule = repeatRule,
            now = now,
        )
        if (!updated) return false
        refreshReminder(id)
        // AC-5.4：修改模板后，已存在但尚未完成的未来实例跟随新地址重排，
        // 已完成的历史实例保持不变。
        if (repeatRule != null && draft.dueAt != null) {
            syncFutureInstances(
                templateId = id,
                previousDueAt = before?.dueAt,
                previousRule = before?.repeatRule,
            )
        }
        return true
    }

    /** 勾选／取消勾选任务，并记录状态变更历史（已完成再次勾选 → 重开为进行中，BR-4.1）。 */
    suspend fun toggleTask(id: Long) {
        val now = System.currentTimeMillis()
        val before = getTask(id)?.status
        taskDao.toggleStatusWithHistory(id, now)
        // 完成后取消提醒并生成下一次实例；重开时按最新时间重新登记。
        if (before != TaskStatus.COMPLETED && getTask(id)?.status == TaskStatus.COMPLETED) {
            reminderScheduler?.cancel(id)
            generateNextInstance(id, now)
        } else {
            refreshReminder(id)
        }
    }

    /**
     * 按状态机把任务切换到 [targetStatus]，并记录 status 历史（T41 / BR-4.1 / BR-4.4）。
     *
     * 合法流转：未开始→进行中、未开始→已完成、进行中→已完成、已完成→进行中（重开）。
     * 完成时写入完成时间，重开时清空完成时间。
     *
     * @return true 表示流转成功；任务不存在、已删除、原地不动或非法流转时返回 false
     */
    suspend fun setStatus(id: Long, targetStatus: Int): Boolean {
        val now = System.currentTimeMillis()
        val changed = taskDao.setStatusWithHistory(id, targetStatus, now)
        if (changed) {
            if (targetStatus == TaskStatus.COMPLETED) {
                reminderScheduler?.cancel(id)
                generateNextInstance(id, now)
            } else {
                refreshReminder(id)
            }
        }
        return changed
    }

    /**
     * 软删除任务，并记录删除历史。
     *
     * 定期任务的实例或模板只删除这一次；由界面调 [deleteTaskWithFutureInstances]
     * 处理「本次及未来」。
     */
    suspend fun deleteTask(id: Long) {
        taskDao.softDeleteWithHistory(id, System.currentTimeMillis())
        reminderScheduler?.cancel(id)
    }

    /**
     * 删除当前任务及同一系列中尚未完成的未来实例（BR-5.5）。
     *
     * 已完成的实例作为历史保留；返回被删除的任务 id，界面据此提供撤销。
     *
     * @return 被软删除的任务 id 列表
     */
    suspend fun deleteTaskWithFutureInstances(id: Long): List<Long> {
        val now = System.currentTimeMillis()
        val deleted = taskDao.softDeleteWithFutureHistory(id, now)
        deleted.forEach { reminderScheduler?.cancel(it) }
        return deleted
    }

    /**
     * 结束定期任务的重复（EF-1）：清除整个系列的规则并写 repeat_end 历史。
     *
     * @return true 表示规则已结束；任务不存在或已删除时返回 false
     */
    suspend fun endRepeat(id: Long): Boolean {
        val now = System.currentTimeMillis()
        val rule = getTask(id)?.repeatRule
        return taskDao.endRepeatWithHistory(id, rule, now)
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
        val now = System.currentTimeMillis()
        val completed = taskDao.markCompletedWithHistory(id, now)
        if (completed) {
            reminderScheduler?.cancel(id)
            generateNextInstance(id, now)
        }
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
        // 通知总开关关闭时只记录 snooze 历史，不再排期。
        if (!isNotificationEnabled()) return false
        scheduler.scheduleAt(id, now + delayMillis)
        return true
    }

    /**
     * 闹钟到点后领取一次提醒。
     *
     * 通知总开关关闭时直接忽略，不消耗提醒也不写历史，重新打开后可再次排期。
     *
     * @return 需要展示通知的任务；任务已删除、已完成、已提醒过或通知已关闭时返回 null
     */
    suspend fun consumeReminder(id: Long): Task? {
        if (!isNotificationEnabled()) return null
        val now = System.currentTimeMillis()
        val task = taskDao.consumeReminderWithHistory(id, now) ?: return null
        // BR-5.4：提醒发出后也可以先行生成下一次；与完成路径按到期时刻查重，不会重复。
        generateNextInstance(id, now)
        return task.toDomain()
    }

    /**
     * 启动／开机巡检：补排未来 48 小时内到期的提醒（BR-3.7）。
     *
     * 设备重启或应用被杀后系统可能丢失闹钟，统一在这里重建。
     * 定期任务的补生成先于通知开关判断：关闭通知不影响任务循环（EF-1）。
     */
    suspend fun rescheduleUpcomingReminders() {
        val now = System.currentTimeMillis()
        catchUpRepeatInstances(now)
        if (reminderScheduler == null) return
        if (!isNotificationEnabled()) return
        val until = now + RESCHEDULE_WINDOW_MILLIS
        taskDao.getActiveTasksDueBefore(until).forEach { refreshReminder(it.id) }
    }

    /**
     * 定期任务的启动巡检（BR-5.4）：
     * 已过期待完成、但还没有生成后继实例时补生成一次，每个系列最多补 1 条，避免一次生成一大串。
     */
    private suspend fun catchUpRepeatInstances(now: Long) {
        val seriesSeen = mutableSetOf<Long>()
        taskDao.getRepeatingTasks()
            .filter { it.status != TaskStatus.COMPLETED }
            .filter { (it.dueAt ?: Long.MAX_VALUE) <= now }
            .forEach { task ->
                val seriesId = task.repeatParentId ?: task.id
                if (!seriesSeen.add(seriesId)) return@forEach
                generateNextInstance(task.id, now)
            }
    }

    /**
     * 为已完成的定期任务生成下一次实例（BR-5.4 / BR-5.6）。
     *
     * 规则缺省、没有到期时间或已存在同一到期时刻的实例时不做任何事；
     * 新实例的提醒沿用 FR-3 的闹钟链路，由 [refreshReminder] 统一登记。
     */
    private suspend fun generateNextInstance(sourceId: Long, now: Long) {
        val source = taskDao.getById(sourceId) ?: return
        val rule = RepeatRule.parse(source.repeatRule) ?: return
        val dueAt = source.dueAt ?: return
        val nextDueAt = rule.nextOccurrence(dueAt) ?: return
        val newId = taskDao.generateNextInstanceWithHistory(
            sourceId = sourceId,
            nextDueAt = nextDueAt,
            now = now,
            remark = "下一次：${formatShortDateTime(nextDueAt)}",
        ) ?: return
        refreshReminder(newId)
    }

    /**
     * AC-5.4：修改系列模板后，把由旧规则推导出的那一条未来实例对齐到新时刻。
     *
     * 只处理「模板」本身（实例的 repeat_parent_id 非空时不向后传递），
     * 并且只重排「上一次到期时间按旧规则推导出的下一次」这条实例：
     * 如果系列已经推进得更远（更靠后的实例已完成），就不回拨，避免覆盖历史。
     * 已完成实例永远不动。
     *
     * @param previousDueAt 编辑前的到期时间；null 表示原本没有到期时间，无需对齐
     * @param previousRule 编辑前的规则副本；null 表示原本不重复
     */
    private suspend fun syncFutureInstances(
        templateId: Long,
        previousDueAt: Long?,
        previousRule: String?,
    ) {
        val template = taskDao.getById(templateId) ?: return
        if (template.repeatParentId != null) return
        val rule = RepeatRule.parse(template.repeatRule) ?: return
        val dueAt = template.dueAt ?: return
        if (previousDueAt == null) return
        val oldNext = RepeatRule.parse(previousRule)?.nextOccurrence(previousDueAt) ?: return
        val nextDueAt = rule.nextOccurrence(dueAt) ?: return
        if (oldNext == nextDueAt) return

        val instance = taskDao.getPendingFutureInstances(
            seriesId = templateId,
            afterDue = Long.MIN_VALUE,
            excludeId = templateId,
        ).firstOrNull { it.dueAt == oldNext } ?: return
        val now = System.currentTimeMillis()
        taskDao.updateDueAt(instance.id, nextDueAt, now)
        refreshReminder(instance.id)
    }

    /** 详情页/历史里使用的短日期时间：MM-dd HH:mm。 */
    private fun formatShortDateTime(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(SHORT_DATE_FORMATTER)

    /**
     * 按任务最新数据登记提醒，并把提醒状态同步到数据库：
     * - 算出未来时刻：清除旧的「已提醒／已错过」标记，允许再次提醒；
     * - 算出的时刻已过：标记为「已错过」，不补排闹钟；
     * - 通知总开关关闭：取消闹钟，不改提醒状态。
     */
    private suspend fun refreshReminder(taskId: Long) {
        val scheduler = reminderScheduler ?: return
        val task = getTask(taskId)
        if (task == null || task.isCompleted) {
            scheduler.cancel(taskId)
            return
        }
        if (!isNotificationEnabled()) {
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

    /**
     * 读取设置里的默认提醒提前量（分钟）；未设置时按 SRS 默认 10 分钟处理。
     */
    suspend fun getDefaultRemindOffsetMin(): Int =
        settingDao.getValue(KEY_DEFAULT_REMIND_OFFSET)?.toIntOrNull()
            ?: AppSettings.DEFAULT_REMIND_OFFSET_MIN

    /** 观察用户设置（SR-1）：默认提前量、通知开关、主题。 */
    fun observeSettings(): Flow<AppSettings> =
        settingDao.observeAll().map { parseSettings(it) }

    /** 一次性读取用户设置。 */
    suspend fun getSettings(): AppSettings = parseSettings(settingDao.observeAll().first())

    /** 修改默认提醒提前量（分钟），新建任务与跟随默认的任务立即使用新值。 */
    suspend fun setDefaultRemindOffsetMin(minutes: Int) {
        settingDao.put(SettingEntity(KEY_DEFAULT_REMIND_OFFSET, minutes.coerceAtLeast(0).toString()))
        // 已存在且跟随默认的任务需要按新默认值重新登记提醒。
        taskDao.getActiveTasksWithDue()
            .filter { it.remindState != Task.REMIND_DONE && it.remindOffsetMin == null }
            .forEach { refreshReminder(it.id) }
    }

    /**
     * 修改通知总开关（SR-1）。
     *
     * 关闭时取消所有未完成任务的闹钟，接收器也会忽略遗留广播；
     * 重新打开时为未完成任务重新登记提醒。
     */
    suspend fun setNotificationEnabled(enabled: Boolean) {
        settingDao.put(SettingEntity(KEY_NOTIFICATION_ENABLED, enabled.toString()))
        val scheduler = reminderScheduler ?: return
        if (!enabled) {
            taskDao.getAllIds().forEach { scheduler.cancel(it) }
        } else {
            taskDao.getActiveTasksWithDue()
                .filter { it.remindState != Task.REMIND_DONE }
                .forEach { refreshReminder(it.id) }
        }
    }

    /** 修改主题模式（SR-1）。 */
    suspend fun setTheme(mode: ThemeMode) {
        settingDao.put(SettingEntity(KEY_THEME, mode.storageValue))
    }

    /** 读取通知总开关；未设置时默认开启。 */
    private suspend fun isNotificationEnabled(): Boolean =
        settingDao.getValue(KEY_NOTIFICATION_ENABLED)?.toBooleanStrictOrNull() ?: true

    /** setting 表键值对 → 领域设置模型，缺省值按 SRS 默认。 */
    private fun parseSettings(rows: List<SettingEntity>): AppSettings {
        val map = rows.associate { it.key to it.value }
        return AppSettings(
            defaultRemindOffsetMin = map[KEY_DEFAULT_REMIND_OFFSET]?.toIntOrNull()
                ?: AppSettings.DEFAULT_REMIND_OFFSET_MIN,
            notificationEnabled = map[KEY_NOTIFICATION_ENABLED]?.toBooleanStrictOrNull() ?: true,
            themeMode = ThemeMode.fromStorage(map[KEY_THEME]),
        )
    }

    /**
     * 清空全部数据（SR-3）：删除任务与历史、自定义分类、设置，取消所有闹钟，
     * 然后重建内置分类与默认设置；权限引导记录保留，避免重复弹首次引导。
     */
    suspend fun clearAllData() {
        reminderScheduler?.let { scheduler ->
            taskDao.getAllIds().forEach { scheduler.cancel(it) }
        }
        val notificationAsked = settingDao.getValue(KEY_NOTIFICATION_PERMISSION_ASKED)
        val exactAlarmAsked = settingDao.getValue(KEY_EXACT_ALARM_PERMISSION_ASKED)

        taskDao.clearAllWithHistory()
        categoryDao.deleteAll()
        settingDao.clear()
        seedIfEmpty()

        val restore = buildList {
            notificationAsked?.let { add(SettingEntity(KEY_NOTIFICATION_PERMISSION_ASKED, it)) }
            exactAlarmAsked?.let { add(SettingEntity(KEY_EXACT_ALARM_PERMISSION_ASKED, it)) }
        }
        if (restore.isNotEmpty()) settingDao.putAll(restore)
    }

    /**
     * 一键注入 SRS 6.5 的 10 条基线验收数据（基准日 2026-12-09）。
     *
     * 会先清空现有任务与自定义分类并重建内置分类，保证列表顺序、分类角标与统计口径
     * 与表 6-8 完全一致；用户设置保持不变（缺失时补默认值）。
     */
    suspend fun injectBaselineData() {
        reminderScheduler?.let { scheduler ->
            taskDao.getAllIds().forEach { scheduler.cancel(it) }
        }
        taskDao.clearAllWithHistory()
        categoryDao.deleteAll()
        val now = System.currentTimeMillis()
        insertBuiltinCategories(now)
        ensureDefaultSettings()

        val zone = ZoneId.systemDefault()
        fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
            LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

        val created = at(2026, 12, 3, 9, 0)
        val workId = categoryDao.getByName(CategoryRules.BUILTIN_WORK)?.id ?: return
        val studyId = categoryDao.getByName(CategoryRules.BUILTIN_STUDY)?.id ?: return
        val lifeId = categoryDao.getByName(CategoryRules.BUILTIN_LIFE)?.id ?: return

        data class Spec(
            val title: String,
            val categoryId: Long,
            val priority: Int,
            val dueAt: Long?,
            val status: Int,
            val completedAt: Long? = null,
            val startedAt: Long? = null,
        )

        val specs = listOf(
            Spec("提交移动应用实验报告", studyId, Task.PRIORITY_HIGH, at(2026, 12, 9, 18, 0), TaskStatus.NOT_STARTED),
            Spec(
                "背 30 个单词", studyId, Task.PRIORITY_MEDIUM, at(2026, 12, 9, 21, 0),
                TaskStatus.IN_PROGRESS, startedAt = at(2026, 12, 9, 8, 30),
            ),
            Spec("小组周会（讨论分工）", workId, Task.PRIORITY_HIGH, at(2026, 12, 9, 20, 0), TaskStatus.NOT_STARTED),
            Spec("买牛奶", lifeId, Task.PRIORITY_LOW, at(2026, 12, 4, 19, 0), TaskStatus.NOT_STARTED),
            Spec(
                "健身 30 分钟", lifeId, Task.PRIORITY_MEDIUM, at(2026, 12, 7, 20, 0),
                TaskStatus.COMPLETED, completedAt = at(2026, 12, 7, 20, 40),
            ),
            Spec(
                "复习 Compose 状态管理", studyId, Task.PRIORITY_HIGH, at(2026, 12, 6, 21, 0),
                TaskStatus.COMPLETED, completedAt = at(2026, 12, 6, 22, 10),
            ),
            Spec(
                "缴纳话费", lifeId, Task.PRIORITY_MEDIUM, at(2026, 12, 12, 10, 0),
                TaskStatus.COMPLETED, completedAt = at(2026, 12, 12, 9, 20),
            ),
            Spec("读《Android 编程权威指南》第 8 章", studyId, Task.PRIORITY_LOW, at(2026, 12, 14, 21, 0), TaskStatus.NOT_STARTED),
            Spec("学 Ktor（想法，未定时间）", studyId, Task.PRIORITY_LOW, null, TaskStatus.NOT_STARTED),
            Spec(
                "整理课程设计文档模板", workId, Task.PRIORITY_MEDIUM, at(2026, 12, 9, 12, 0),
                TaskStatus.COMPLETED, completedAt = at(2026, 12, 9, 11, 35),
            ),
        )

        val ids = taskDao.insertAll(
            specs.map { spec ->
                TaskEntity(
                    title = spec.title,
                    categoryId = spec.categoryId,
                    dueAt = spec.dueAt,
                    priority = spec.priority,
                    status = spec.status,
                    completedAt = spec.completedAt,
                    remindState = Task.REMIND_NOT_REMINDED,
                    createdAt = created,
                    updatedAt = spec.completedAt ?: created,
                )
            }
        )
        ids.forEachIndexed { index, taskId ->
            val spec = specs[index]
            taskHistoryDao.insert(
                TaskHistoryEntity(
                    taskId = taskId,
                    changeType = "create",
                    fromValue = null,
                    toValue = TaskStatus.NOT_STARTED.toString(),
                    changedAt = created,
                )
            )
            spec.startedAt?.let { startedAt ->
                taskHistoryDao.insert(
                    TaskHistoryEntity(
                        taskId = taskId,
                        changeType = "status",
                        fromValue = TaskStatus.NOT_STARTED.toString(),
                        toValue = TaskStatus.IN_PROGRESS.toString(),
                        changedAt = startedAt,
                    )
                )
            }
            spec.completedAt?.let { completedAt ->
                taskHistoryDao.insert(
                    TaskHistoryEntity(
                        taskId = taskId,
                        changeType = "status",
                        fromValue = TaskStatus.NOT_STARTED.toString(),
                        toValue = TaskStatus.COMPLETED.toString(),
                        changedAt = completedAt,
                    )
                )
            }
        }
    }

    /**
     * 首次安装时写入内置分类与默认设置。
     *
     * 用分类表是否为空判断「首次」，这样用户删光任务后不会再次生成示例数据；
     * 分类写入使用 IGNORE 冲突策略，重复调用也安全。
     */
    suspend fun seedIfEmpty() {
        if (categoryDao.count() > 0) {
            migrateLegacyDefaultOffset()
            return
        }
        insertBuiltinCategories(System.currentTimeMillis())
        settingDao.putAll(
            defaultSettings() + SettingEntity(KEY_DEFAULT_OFFSET_MIGRATED, VALUE_TRUE)
        )
    }

    /** 写入工作／学习／生活三个内置分类。 */
    private suspend fun insertBuiltinCategories(now: Long) {
        categoryDao.insertAll(
            listOf(
                CategoryEntity(
                    name = CategoryRules.BUILTIN_WORK,
                    color = CATEGORY_COLOR_WORK,
                    sortOrder = 0,
                    isBuiltin = 1,
                    createdAt = now,
                ),
                CategoryEntity(
                    name = CategoryRules.BUILTIN_STUDY,
                    color = CATEGORY_COLOR_STUDY,
                    sortOrder = 1,
                    isBuiltin = 1,
                    createdAt = now,
                ),
                CategoryEntity(
                    name = CategoryRules.BUILTIN_LIFE,
                    color = CATEGORY_COLOR_LIFE,
                    sortOrder = 2,
                    isBuiltin = 1,
                    createdAt = now,
                ),
            )
        )
    }

    /** 默认设置：默认提前 10 分钟（SRS）、通知开启、主题跟随系统。 */
    private fun defaultSettings(): List<SettingEntity> = listOf(
        SettingEntity(KEY_DEFAULT_REMIND_OFFSET, AppSettings.DEFAULT_REMIND_OFFSET_MIN.toString()),
        SettingEntity(KEY_NOTIFICATION_ENABLED, VALUE_TRUE),
        SettingEntity(KEY_THEME, ThemeMode.SYSTEM.storageValue),
    )

    /** 为缺失的设置项补上默认值，不覆盖用户已修改的值。 */
    private suspend fun ensureDefaultSettings() {
        defaultSettings().forEach { setting ->
            if (settingDao.getValue(setting.key) == null) settingDao.put(setting)
        }
        if (settingDao.getValue(KEY_DEFAULT_OFFSET_MIGRATED) == null) {
            settingDao.put(SettingEntity(KEY_DEFAULT_OFFSET_MIGRATED, VALUE_TRUE))
        }
    }

    /**
     * 旧版本把默认提前量误写为 0；升级后首次启动时一次性修正为 SRS 默认的 10 分钟。
     * 之后用户在设置页主动选择 0 不会被再次改回。
     */
    private suspend fun migrateLegacyDefaultOffset() {
        if (settingDao.getValue(KEY_DEFAULT_OFFSET_MIGRATED) == VALUE_TRUE) return
        val stored = settingDao.getValue(KEY_DEFAULT_REMIND_OFFSET)
        if (stored == null || stored == "0") {
            settingDao.put(
                SettingEntity(KEY_DEFAULT_REMIND_OFFSET, AppSettings.DEFAULT_REMIND_OFFSET_MIN.toString())
            )
        }
        settingDao.put(SettingEntity(KEY_DEFAULT_OFFSET_MIGRATED, VALUE_TRUE))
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
     * 校验新建/改名时的分类名称（非空、长度、保留名）。
     *
     * @return 错误提示文案；合法时返回 null
     */
    private fun validateNewCategoryName(trimmed: String): String? = when {
        trimmed.isEmpty() -> MSG_EMPTY_CATEGORY_NAME
        trimmed.length > CategoryRules.MAX_NAME_LENGTH -> MSG_CATEGORY_NAME_TOO_LONG
        trimmed == CategoryRules.FALLBACK_NAME -> MSG_RESERVED_CATEGORY_NAME
        else -> null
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

    /** 分类计数查询行 → 领域模型。 */
    private fun CategoryWithCountRow.toDomain(): CategoryCount = CategoryCount(
        category = category.toDomain(),
        activeCount = activeCount,
        totalCount = totalCount,
    )

    /** Room 历史实体 → 领域模型。 */
    private fun TaskHistoryEntity.toDomain(): TaskHistory = TaskHistory(
        id = id,
        taskId = taskId,
        changeType = changeType,
        fromValue = fromValue,
        toValue = toValue,
        changedAt = changedAt,
        remark = remark,
    )

    companion object {
        /** 标题最大长度，对应表 6-2 的 1～50 字约束。 */
        private const val MAX_TITLE_LENGTH = 50

        /** 备注最大长度，对应表 6-2 的 ≤ 500 字约束。 */
        private const val MAX_NOTE_LENGTH = 500

        private const val DEFAULT_CATEGORY_NAME = CategoryRules.BUILTIN_WORK

        private const val CATEGORY_COLOR_WORK = 0xFF5B5BD6.toInt()
        private const val CATEGORY_COLOR_STUDY = 0xFF8E6CF0.toInt()
        private const val CATEGORY_COLOR_LIFE = 0xFFFF8FB1.toInt()

        private const val MSG_EMPTY_CATEGORY_NAME = "请输入分类名称"
        private const val MSG_CATEGORY_NAME_TOO_LONG = "分类名称不能超过 ${CategoryRules.MAX_NAME_LENGTH} 个字"
        private const val MSG_DUPLICATE_CATEGORY = "已存在同名分类"
        private const val MSG_RESERVED_CATEGORY_NAME = "「其他」为系统保留分类名"
        private const val MSG_CATEGORY_NOT_FOUND = "分类不存在"
        private const val MSG_BUILTIN_READONLY_NAME = "内置分类不能改名"
        private const val MSG_BUILTIN_UNDELETABLE = "内置分类不能删除"
        private const val MSG_FALLBACK_UNDELETABLE = "「其他」分类不能删除"
        private const val MSG_LAST_CATEGORY = "至少保留一个分类"
        private const val MSG_CATEGORY_DELETE_FAILED = "分类删除失败，请重试"

        private const val KEY_DEFAULT_REMIND_OFFSET = "default_remind_offset"
        private const val KEY_NOTIFICATION_ENABLED = "notification_enabled"
        private const val KEY_THEME = "theme"

        /** 标记「旧版默认提前量 0→10 的一次性修正已完成」。 */
        private const val KEY_DEFAULT_OFFSET_MIGRATED = "default_offset_migrated_v10"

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

        private val SHORT_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("MM-dd HH:mm")
    }
}
