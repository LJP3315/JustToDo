package com.lyon.justtodo.domain.model

/**
 * 领域层的任务模型。
 *
 * UI 只依赖该模型，不直接依赖 Room 实体，避免数据层实现细节泄漏到界面层
 * （需求文档 NFR-M1：ui / data / domain 分层）。
 *
 * @property id 任务主键
 * @property title 标题（1～50 字）
 * @property status 状态，取值见 [TaskStatus]
 * @property priority 优先级：0 低 / 1 中 / 2 高
 * @property dueAt 到期时间（毫秒时间戳），null 表示无到期时间
 * @property categoryId 所属分类 id
 */
data class Task(
    val id: Long,
    val title: String,
    val status: Int = TaskStatus.NOT_STARTED,
    val priority: Int = PRIORITY_MEDIUM,
    val dueAt: Long? = null,
    val categoryId: Long = 0L,
) {
    /** 是否已完成（status = 2）。 */
    val isCompleted: Boolean get() = status == TaskStatus.COMPLETED

    companion object {
        const val PRIORITY_LOW = 0
        const val PRIORITY_MEDIUM = 1
        const val PRIORITY_HIGH = 2
    }
}

/**
 * 任务状态常量，对应需求文档表 6-6：0 未开始 / 1 进行中 / 2 已完成。
 */
object TaskStatus {
    const val NOT_STARTED = 0
    const val IN_PROGRESS = 1
    const val COMPLETED = 2
}
