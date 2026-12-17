package com.lyon.justtodo.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.data.local.entity.TaskHistoryEntity
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskChangeType
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.model.TaskStatusRules
import kotlinx.coroutines.flow.Flow

/**
 * 任务表访问入口（表 6-2）及任务写操作的事务封装。
 *
 * 需求文档 6.4 要求「任务写操作与历史写入必须同一事务」，
 * 因此把写任务 + 写历史的组合操作放在带 @Transaction 的默认方法里，
 * 保证任何一步失败都整体回滚。
 */
@Dao
interface TaskDao {

    /**
     * 观察所有未删除的任务，按首页默认顺序返回：
     * 1. 未完成在前、已完成在后；
     * 2. 未完成按到期时间升序，无到期时间的排最后；
     * 3. 同到期时间按优先级降序（BR-1.8）；
     * 4. 已完成按完成时间倒序。
     */
    @Query(
        """
        SELECT * FROM task
        WHERE is_deleted = 0
        ORDER BY
            CASE WHEN status = 2 THEN 1 ELSE 0 END ASC,
            CASE WHEN status = 2 THEN completed_at END DESC,
            CASE WHEN status <> 2 AND due_at IS NULL THEN 1 ELSE 0 END ASC,
            CASE WHEN status <> 2 THEN due_at END ASC,
            CASE WHEN status <> 2 THEN priority ELSE -1 END DESC,
            id ASC
        """
    )
    fun observeTasks(): Flow<List<TaskEntity>>

    /**
     * 观察指定分类下未删除的任务，排序规则与 [observeTasks] 一致（T23 分类筛选查询）。
     */
    @Query(
        """
        SELECT * FROM task
        WHERE is_deleted = 0 AND category_id = :categoryId
        ORDER BY
            CASE WHEN status = 2 THEN 1 ELSE 0 END ASC,
            CASE WHEN status = 2 THEN completed_at END DESC,
            CASE WHEN status <> 2 AND due_at IS NULL THEN 1 ELSE 0 END ASC,
            CASE WHEN status <> 2 THEN due_at END ASC,
            CASE WHEN status <> 2 THEN priority ELSE -1 END DESC,
            id ASC
        """
    )
    fun observeTasksByCategory(categoryId: Long): Flow<List<TaskEntity>>

    /** 按主键查任务，供事务方法内部使用。 */
    @Query("SELECT * FROM task WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TaskEntity?

    /** 观察单条任务（含软删除标记），供任务详情页实时刷新。 */
    @Query("SELECT * FROM task WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<TaskEntity?>

    /**
     * 查询在 [until] 之前到期、且未完成、未删除、尚未提醒过的任务，供启动巡检补排提醒（BR-3.7）。
     *
     * `remind_state = 1` 是「已提醒」：提醒已经发出过，巡检不能把它重新排一遍，
     * 更不能把状态降级成「已错过」。已逾期的未提醒任务仍会查到，由调用方标记为「已错过」。
     */
    @Query(
        """
        SELECT * FROM task
        WHERE is_deleted = 0 AND status <> 2 AND remind_state <> 1
            AND due_at IS NOT NULL AND due_at <= :until
        ORDER BY due_at ASC
        """
    )
    suspend fun getActiveTasksDueBefore(until: Long): List<TaskEntity>

    /**
     * 查询全部未完成、未删除且有到期时间的任务（不限是否提醒过）。
     * 关闭通知开关时用于取消所有待发闹钟。
     */
    @Query(
        """
        SELECT * FROM task
        WHERE is_deleted = 0 AND status <> 2 AND due_at IS NOT NULL
        ORDER BY due_at ASC
        """
    )
    suspend fun getActiveTasksWithDue(): List<TaskEntity>

    /** 查询全部任务 id（含已软删除），清空数据时用于取消闹钟。 */
    @Query("SELECT id FROM task")
    suspend fun getAllIds(): List<Long>

    /** 插入任务，返回自增主键。 */
    @Insert
    suspend fun insert(task: TaskEntity): Long

    /** 批量插入任务（注入基线数据使用），返回自增主键列表。 */
    @Insert
    suspend fun insertAll(tasks: List<TaskEntity>): List<Long>

    /** 清空全部任务历史与任务（事务内先删历史再删任务，避免外键约束）。 */
    @Transaction
    suspend fun clearAllWithHistory() {
        deleteAllHistory()
        deleteAllTasks()
    }

    /** 清空任务历史表。 */
    @Query("DELETE FROM task_history")
    suspend fun deleteAllHistory()

    /** 清空任务表。 */
    @Query("DELETE FROM task")
    suspend fun deleteAllTasks()

    /** 插入一条历史记录。 */
    @Insert
    suspend fun insertHistory(history: TaskHistoryEntity)

    /** 更新状态与完成时间，并把版本号 +1。 */
    @Query(
        "UPDATE task SET status = :status, completed_at = :completedAt, " +
            "updated_at = :now, version = version + 1 WHERE id = :id"
    )
    suspend fun updateStatus(id: Long, status: Int, completedAt: Long?, now: Long)

    /** 软删除：只置 is_deleted = 1，并让版本号 +1。 */
    @Query("UPDATE task SET is_deleted = 1, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun softDelete(id: Long, now: Long)

    /** 恢复软删除：只把 is_deleted 改回 0，并让版本号 +1。 */
    @Query(
        "UPDATE task SET is_deleted = 0, updated_at = :now, version = version + 1 " +
            "WHERE id = :id AND is_deleted = 1"
    )
    suspend fun restore(id: Long, now: Long): Int

    /**
     * 只更新提醒状态，不增加版本号。
     *
     * 提醒是系统行为，不算用户编辑；`version` 留给编辑与同步逻辑使用。
     */
    @Query(
        "UPDATE task SET remind_state = :state, updated_at = :now " +
            "WHERE id = :id AND is_deleted = 0"
    )
    suspend fun updateRemindState(id: Long, state: Int, now: Long)

    /**
     * 更新任务可编辑字段（不含状态与删除标记），并让版本号 +1。
     * @return 受影响行数；0 表示任务不存在或已删除
     */
    @Query(
        """
        UPDATE task SET
            title = :title,
            note = :note,
            category_id = :categoryId,
            due_at = :dueAt,
            remind_offset_min = :remindOffsetMin,
            priority = :priority,
            updated_at = :now,
            version = version + 1
        WHERE id = :id AND is_deleted = 0
        """
    )
    suspend fun updateFields(
        id: Long,
        title: String,
        note: String?,
        categoryId: Long,
        dueAt: Long?,
        remindOffsetMin: Int?,
        priority: Int,
        now: Long,
    ): Int

    /**
     * 新建任务并写一条 create 历史（同一事务）。
     * @return 新任务主键
     */
    @Transaction
    suspend fun createWithHistory(task: TaskEntity, now: Long): Long {
        val id = insert(task)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.CREATE,
                fromValue = null,
                toValue = TaskStatus.NOT_STARTED.toString(),
                changedAt = now,
            )
        )
        return id
    }

    /**
     * 切换完成状态并写一条 status 历史（同一事务）。
     * 已完成 → 进行中（重开，清空完成时间）；未开始／进行中 → 已完成（记录完成时间）。
     * 已删除或状态非法的任务不做任何变更。
     */
    @Transaction
    suspend fun toggleStatusWithHistory(id: Long, now: Long) {
        val task = getById(id) ?: return
        if (task.isDeleted == 1) return
        val newStatus = TaskStatusRules.toggleTarget(task.status)
        if (!TaskStatusRules.canTransition(task.status, newStatus)) return
        val completedAt = if (newStatus == TaskStatus.COMPLETED) now else null
        updateStatus(id = id, status = newStatus, completedAt = completedAt, now = now)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.STATUS,
                fromValue = task.status.toString(),
                toValue = newStatus.toString(),
                changedAt = now,
            )
        )
    }

    /**
     * 按状态机流转到 [targetStatus] 并写一条 status 历史（同一事务，T41 / BR-4.1）。
     *
     * 合法流转只有 0→1、0→2、1→2、2→1；切到已完成时写入完成时间，
     * 重开（2→1）及其它非完成目标状态都会清空完成时间（BR-4.4）。
     *
     * @return true 表示流转成功；任务不存在、已删除、原地不动或非法流转时返回 false，不写历史
     */
    @Transaction
    suspend fun setStatusWithHistory(id: Long, targetStatus: Int, now: Long): Boolean {
        val task = getById(id) ?: return false
        if (task.isDeleted == 1) return false
        if (!TaskStatusRules.canTransition(task.status, targetStatus)) return false

        val completedAt = if (targetStatus == TaskStatus.COMPLETED) now else null
        updateStatus(id = id, status = targetStatus, completedAt = completedAt, now = now)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.STATUS,
                fromValue = task.status.toString(),
                toValue = targetStatus.toString(),
                changedAt = now,
            )
        )
        return true
    }

    /**
     * 编辑任务并写一条 edit 历史（同一事务）。
     *
     * @return true 表示更新成功；任务不存在或已删除时返回 false，不写历史
     */
    @Transaction
    suspend fun updateWithHistory(
        id: Long,
        title: String,
        note: String?,
        categoryId: Long,
        dueAt: Long?,
        remindOffsetMin: Int?,
        priority: Int,
        now: Long,
    ): Boolean {
        val task = getById(id) ?: return false
        if (task.isDeleted == 1) return false
        val affected = updateFields(
            id = id,
            title = title,
            note = note,
            categoryId = categoryId,
            dueAt = dueAt,
            remindOffsetMin = remindOffsetMin,
            priority = priority,
            now = now,
        )
        if (affected == 0) return false
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.EDIT,
                fromValue = snapshotOf(task),
                toValue = snapshotOf(
                    title = title,
                    note = note,
                    categoryId = categoryId,
                    dueAt = dueAt,
                    remindOffsetMin = remindOffsetMin,
                    priority = priority,
                ),
                changedAt = now,
            )
        )
        return true
    }

    /**
     * 软删除任务并写一条 delete 历史（同一事务）。
     * 已删除的任务直接返回，避免重复写历史。
     */
    @Transaction
    suspend fun softDeleteWithHistory(id: Long, now: Long) {
        val task = getById(id) ?: return
        if (task.isDeleted == 1) return
        softDelete(id, now)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.DELETE,
                fromValue = "0",
                toValue = "1",
                changedAt = now,
            )
        )
    }

    /**
     * 恢复软删除任务并写一条 restore 历史（同一事务）。
     *
     * @return true 表示恢复成功；任务不存在或未删除时返回 false
     */
    @Transaction
    suspend fun restoreWithHistory(id: Long, now: Long): Boolean {
        val task = getById(id) ?: return false
        if (task.isDeleted == 0) return false
        if (restore(id, now) == 0) return false
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.RESTORE,
                fromValue = "1",
                toValue = "0",
                changedAt = now,
            )
        )
        return true
    }

    /**
     * 闹钟到点后「领取」一次提醒（同一事务）。
     *
     * 只有任务仍存在、未删除、未完成、且尚未提醒过时才返回任务实体；
     * 同时把 remind_state 置为已提醒并写一条 remind 历史，防止重复通知（BR-3.6）。
     *
     * @return 需要展示通知的任务；不应提醒时返回 null
     */
    @Transaction
    suspend fun consumeReminderWithHistory(id: Long, now: Long): TaskEntity? {
        val task = getById(id) ?: return null
        if (task.isDeleted == 1) return null
        if (task.status == TaskStatus.COMPLETED) return null
        if (task.remindState == Task.REMIND_DONE) return null

        updateRemindState(id, Task.REMIND_DONE, now)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.REMIND,
                fromValue = task.remindState.toString(),
                toValue = Task.REMIND_DONE.toString(),
                changedAt = now,
            )
        )
        return task
    }

    /**
     * 把任务标记为已完成并写一条 status 历史（同一事务）。
     *
     * 与 [toggleStatusWithHistory] 不同：已完成的任务不会被「重开」，
     * 适合通知/弹窗上「完成」按钮的语义。
     *
     * @return true 表示本次确实完成了任务；任务不存在、已删除或已完成时返回 false
     */
    @Transaction
    suspend fun markCompletedWithHistory(id: Long, now: Long): Boolean {
        val task = getById(id) ?: return false
        if (task.isDeleted == 1) return false
        if (!TaskStatusRules.canTransition(task.status, TaskStatus.COMPLETED)) return false

        updateStatus(id = id, status = TaskStatus.COMPLETED, completedAt = now, now = now)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.STATUS,
                fromValue = task.status.toString(),
                toValue = TaskStatus.COMPLETED.toString(),
                changedAt = now,
            )
        )
        return true
    }

    /**
     * 稍后提醒：把提醒状态恢复为「未提醒」并写一条 snooze 历史（同一事务）。
     *
     * 真正的闹钟登记由调用方在事务成功后完成，避免事务里调用系统服务。
     *
     * @return true 表示可以重新排提醒；任务不存在、已删除或已完成时返回 false
     */
    @Transaction
    suspend fun snoozeWithHistory(id: Long, now: Long, remark: String?): Boolean {
        val task = getById(id) ?: return false
        if (task.isDeleted == 1) return false
        if (task.status == TaskStatus.COMPLETED) return false

        updateRemindState(id, Task.REMIND_NOT_REMINDED, now)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = TaskChangeType.SNOOZE,
                fromValue = task.remindState.toString(),
                toValue = Task.REMIND_NOT_REMINDED.toString(),
                changedAt = now,
                remark = remark,
            )
        )
        return true
    }
}

/** 编辑历史的前值快照：只记录用户可编辑的字段，便于详情页展示。 */
private fun snapshotOf(task: TaskEntity): String = snapshotOf(
    title = task.title,
    note = task.note,
    categoryId = task.categoryId,
    dueAt = task.dueAt,
    remindOffsetMin = task.remindOffsetMin,
    priority = task.priority,
)

/** 编辑历史的后值快照，格式与 [snapshotOf] 保持一致。 */
private fun snapshotOf(
    title: String,
    note: String?,
    categoryId: Long,
    dueAt: Long?,
    remindOffsetMin: Int?,
    priority: Int,
): String =
    "title=$title; note=${note.orEmpty()}; categoryId=$categoryId; " +
        "dueAt=${dueAt ?: "null"}; remindOffsetMin=${remindOffsetMin ?: "null"}; priority=$priority"
