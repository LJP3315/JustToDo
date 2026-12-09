package com.lyon.justtodo.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.data.local.entity.TaskHistoryEntity
import com.lyon.justtodo.domain.model.TaskStatus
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
     * 3. 已完成按完成时间倒序。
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
            id ASC
        """
    )
    fun observeTasks(): Flow<List<TaskEntity>>

    /** 按主键查任务，供事务方法内部使用。 */
    @Query("SELECT * FROM task WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TaskEntity?

    /** 插入任务，返回自增主键。 */
    @Insert
    suspend fun insert(task: TaskEntity): Long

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
                changeType = "create",
                fromValue = null,
                toValue = TaskStatus.NOT_STARTED.toString(),
                changedAt = now,
            )
        )
        return id
    }

    /**
     * 切换完成状态并写一条 status 历史（同一事务）。
     * 已完成 → 未开始；未开始／进行中 → 已完成（同时记录完成时间）。
     */
    @Transaction
    suspend fun toggleStatusWithHistory(id: Long, now: Long) {
        val task = getById(id) ?: return
        val newStatus =
            if (task.status == TaskStatus.COMPLETED) TaskStatus.NOT_STARTED else TaskStatus.COMPLETED
        val completedAt = if (newStatus == TaskStatus.COMPLETED) now else null
        updateStatus(id = id, status = newStatus, completedAt = completedAt, now = now)
        insertHistory(
            TaskHistoryEntity(
                taskId = id,
                changeType = "status",
                fromValue = task.status.toString(),
                toValue = newStatus.toString(),
                changedAt = now,
            )
        )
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
                changeType = "delete",
                fromValue = "0",
                toValue = "1",
                changedAt = now,
            )
        )
    }
}
