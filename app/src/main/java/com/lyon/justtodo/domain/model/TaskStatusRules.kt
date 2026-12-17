package com.lyon.justtodo.domain.model

/**
 * 任务状态机规则（BR-4.1）。
 *
 * 状态取值见 [TaskStatus]：0 未开始 / 1 进行中 / 2 已完成。
 * 合法流转只有：
 * - 0 → 1（开始任务）
 * - 0 → 2（未开始直接完成）
 * - 1 → 2（完成任务）
 * - 2 → 1（重开）
 *
 * 其余流转（包括原地不动、回退到未开始等）一律非法。
 */
object TaskStatusRules {

    /** 判断从 [from] 流转到 [to] 是否合法。 */
    fun canTransition(from: Int, to: Int): Boolean = when (from) {
        TaskStatus.NOT_STARTED ->
            to == TaskStatus.IN_PROGRESS || to == TaskStatus.COMPLETED

        TaskStatus.IN_PROGRESS -> to == TaskStatus.COMPLETED
        TaskStatus.COMPLETED -> to == TaskStatus.IN_PROGRESS
        else -> false
    }

    /**
     * 勾选／取消勾选的目标状态：
     * 已完成 → 进行中（重开）；未开始／进行中 → 已完成。
     */
    fun toggleTarget(current: Int): Int = when (current) {
        TaskStatus.COMPLETED -> TaskStatus.IN_PROGRESS
        else -> TaskStatus.COMPLETED
    }

    /** 当前状态下允许切换到的其他合法目标状态，用于详情页禁用非法选项。 */
    fun allowedTargets(from: Int): Set<Int> = ALL_STATUSES
        .filter { it != from && canTransition(from, it) }
        .toSet()

    /** 状态的中文文案；不认识的取值也给出中文兜底，避免界面出现原始数字。 */
    fun labelOf(status: Int): String = when (status) {
        TaskStatus.NOT_STARTED -> "未开始"
        TaskStatus.IN_PROGRESS -> "进行中"
        TaskStatus.COMPLETED -> "已完成"
        else -> "未知状态"
    }

    /** 全部状态，按界面展示顺序排列。 */
    val ALL_STATUSES: List<Int> = listOf(
        TaskStatus.NOT_STARTED,
        TaskStatus.IN_PROGRESS,
        TaskStatus.COMPLETED,
    )
}
