package com.lyon.justtodo.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import com.lyon.justtodo.data.local.entity.TaskHistoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * 任务历史表访问入口（表 6-3）。
 *
 * 历史写入由 [TaskDao] 在任务事务内完成；这里只需要提供时间线查询，
 * 供后续「任务详情页」使用。
 */
@Dao
interface TaskHistoryDao {

    /** 观察某个任务的历史，按变更时间倒序（时间线）。 */
    @Query("SELECT * FROM task_history WHERE task_id = :taskId ORDER BY changed_at DESC, id DESC")
    fun observeForTask(taskId: Long): Flow<List<TaskHistoryEntity>>

    /** 插入一条历史记录（当独立写历史时使用）。 */
    @Insert
    suspend fun insert(history: TaskHistoryEntity)
}
