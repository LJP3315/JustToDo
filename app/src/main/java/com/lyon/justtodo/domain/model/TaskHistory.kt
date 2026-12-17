package com.lyon.justtodo.domain.model

/**
 * 任务历史记录领域模型（表 6-3），供任务详情页时间线展示。
 *
 * @property id 历史主键
 * @property taskId 所属任务 id
 * @property changeType 变更类型，取值见 [TaskChangeType]
 * @property fromValue 变更前值（纯文本／快照）
 * @property toValue 变更后值（纯文本／快照）
 * @property changedAt 变更时间（毫秒时间戳）
 * @property remark 备注，如「稍后 10 分钟」
 */
data class TaskHistory(
    val id: Long,
    val taskId: Long,
    val changeType: String,
    val fromValue: String? = null,
    val toValue: String? = null,
    val changedAt: Long = 0L,
    val remark: String? = null,
)

/** 历史变更类型常量，与数据库 task_history.change_type 的取值一一对应。 */
object TaskChangeType {
    const val CREATE = "create"
    const val EDIT = "edit"
    const val STATUS = "status"
    const val REMIND = "remind"
    const val SNOOZE = "snooze"
    const val DELETE = "delete"
    const val RESTORE = "restore"

    /** 定期任务自动生成下一次实例（EF-1 / BR-5.4）。 */
    const val REPEAT = "repeat"

    /** 结束定期重复（EF-1）。 */
    const val REPEAT_END = "repeat_end"
}
