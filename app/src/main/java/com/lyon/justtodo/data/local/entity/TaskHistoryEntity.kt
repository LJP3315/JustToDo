package com.lyon.justtodo.data.local.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 任务历史实体，对应需求文档表 6-3 `task_history`。
 *
 * 历史只增不改：每次新建、编辑、状态切换、删除（软删）都写一条记录，
 * 与任务写操作放在同一个事务里（见 TaskDao 的 @Transaction 方法）。
 *
 * 索引 (task_id, changed_at DESC) 用于任务详情页的时间线查询。
 */
@Entity(
    tableName = "task_history",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(
            value = ["task_id", "changed_at"],
            orders = [Index.Order.ASC, Index.Order.DESC],
            name = "index_task_history_task_changed",
        ),
    ],
)
data class TaskHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    /** 外键：所属任务。 */
    @ColumnInfo(name = "task_id")
    val taskId: Long,

    /** create / edit / status / remind / snooze / delete / restore。 */
    @ColumnInfo(name = "change_type")
    val changeType: String,

    /** 变更前值（JSON 或纯文本）。 */
    @ColumnInfo(name = "from_value")
    val fromValue: String? = null,

    /** 变更后值。 */
    @ColumnInfo(name = "to_value")
    val toValue: String? = null,

    /** 变更时间（毫秒时间戳）。 */
    @ColumnInfo(name = "changed_at")
    val changedAt: Long,

    /** 备注，如「稍后 10 分钟」。 */
    @ColumnInfo(name = "remark")
    val remark: String? = null,
)
