package com.lyon.justtodo.data.local.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 任务实体，对应需求文档表 6-2 `task`。
 *
 * 提醒字段内联在任务表（[remindOffsetMin]、[remindState]），不单独建提醒表；
 * 定期任务的实例通过 [repeatParentId] 指向模板任务。
 *
 * 索引按需求文档「索引约定」建立：
 * - (status, due_at)：列表排序与今日查询；
 * - (category_id)：分类筛选；
 * - (repeat_parent_id)：为模板外键补索引，避免 Room 报警告。
 */
@Entity(
    tableName = "task",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["repeat_parent_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["status", "due_at"], name = "index_task_status_due_at"),
        Index(value = ["category_id"], name = "index_task_category_id"),
        Index(value = ["repeat_parent_id"], name = "index_task_repeat_parent_id"),
    ],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    /** 标题，1～50 字。 */
    @ColumnInfo(name = "title")
    val title: String,

    /** 备注，≤ 500 字。 */
    @ColumnInfo(name = "note")
    val note: String? = null,

    /** 外键：所属分类。 */
    @ColumnInfo(name = "category_id")
    val categoryId: Long,

    /** 到期时间（毫秒时间戳）；null 表示无到期时间。 */
    @ColumnInfo(name = "due_at")
    val dueAt: Long? = null,

    /** 提醒提前量（分钟）；null 表示使用设置里的默认值。 */
    @ColumnInfo(name = "remind_offset_min")
    val remindOffsetMin: Int? = null,

    /** 优先级：0 低 / 1 中 / 2 高。 */
    @ColumnInfo(name = "priority", defaultValue = "1")
    val priority: Int = 1,

    /** 状态：0 未开始 / 1 进行中 / 2 已完成。 */
    @ColumnInfo(name = "status", defaultValue = "0")
    val status: Int = 0,

    /** 完成时间；重开时置空。 */
    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null,

    /** 提醒状态：0 未提醒 / 1 已提醒 / 2 已错过。 */
    @ColumnInfo(name = "remind_state", defaultValue = "0")
    val remindState: Int = 0,

    /** 简化 RRULE，如 FREQ=WEEKLY;BYDAY=MO,WE；null 表示非定期。 */
    @ColumnInfo(name = "repeat_rule")
    val repeatRule: String? = null,

    /** 指向模板任务：实例非空，模板为空。 */
    @ColumnInfo(name = "repeat_parent_id")
    val repeatParentId: Long? = null,

    /** 软删除标记：0 正常 / 1 已删除。 */
    @ColumnInfo(name = "is_deleted", defaultValue = "0")
    val isDeleted: Int = 0,

    /** 版本号，每次编辑 +1，供 EF-2 同步比较。 */
    @ColumnInfo(name = "version", defaultValue = "1")
    val version: Int = 1,

    /** 创建时间（毫秒时间戳）。 */
    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    /** 最后更新时间（毫秒时间戳）。 */
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
