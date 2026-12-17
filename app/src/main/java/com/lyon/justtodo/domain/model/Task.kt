package com.lyon.justtodo.domain.model

/**
 * 领域层的任务模型。
 *
 * UI 只依赖该模型，不直接依赖 Room 实体，避免数据层实现细节泄漏到界面层
 * （需求文档 NFR-M1：ui / data / domain 分层）。
 *
 * @property id 任务主键
 * @property title 标题（1～50 字）
 * @property note 备注（≤ 500 字），null 表示无备注
 * @property status 状态，取值见 [TaskStatus]
 * @property priority 优先级：0 低 / 1 中 / 2 高
 * @property dueAt 到期时间（毫秒时间戳），null 表示无到期时间
 * @property remindOffsetMin 提醒提前量（分钟），null 表示使用设置里的默认值
 * @property remindState 提醒状态：0 未提醒 / 1 已提醒 / 2 已错过
 * @property categoryId 所属分类 id
 * @property completedAt 完成时间；重开时清空
 * @property repeatRule 简化 RRULE；null 表示非定期任务
 * @property repeatParentId 指向模板任务；实例非空，模板为空
 * @property version 版本号，每次编辑 +1
 * @property createdAt 创建时间
 * @property updatedAt 最后更新时间
 */
data class Task(
    val id: Long,
    val title: String,
    val note: String? = null,
    val status: Int = TaskStatus.NOT_STARTED,
    val priority: Int = PRIORITY_MEDIUM,
    val dueAt: Long? = null,
    val remindOffsetMin: Int? = null,
    val remindState: Int = REMIND_NOT_REMINDED,
    val categoryId: Long = 0L,
    val completedAt: Long? = null,
    val repeatRule: String? = null,
    val repeatParentId: Long? = null,
    val version: Int = 1,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    /** 是否已完成（status = 2）。 */
    val isCompleted: Boolean get() = status == TaskStatus.COMPLETED

    companion object {
        const val PRIORITY_LOW = 0
        const val PRIORITY_MEDIUM = 1
        const val PRIORITY_HIGH = 2

        const val REMIND_NOT_REMINDED = 0
        const val REMIND_DONE = 1
        const val REMIND_MISSED = 2
    }
}

/**
 * 任务表单草稿。
 *
 * 编辑页只提交用户可修改的字段；状态、创建时间、版本号等由数据层维护，
 * 避免界面层直接构造完整实体。
 *
 * @property id 编辑已有任务时非空；新建时为 null
 * @property repeatRule 简化 RRULE；null 表示不重复
 */
data class TaskDraft(
    val id: Long? = null,
    val title: String,
    val note: String? = null,
    val categoryId: Long = 0L,
    val dueAt: Long? = null,
    val remindOffsetMin: Int? = null,
    val priority: Int = Task.PRIORITY_MEDIUM,
    val repeatRule: String? = null,
)

/**
 * 任务状态常量，对应需求文档表 6-6：0 未开始 / 1 进行中 / 2 已完成。
 */
object TaskStatus {
    const val NOT_STARTED = 0
    const val IN_PROGRESS = 1
    const val COMPLETED = 2
}
