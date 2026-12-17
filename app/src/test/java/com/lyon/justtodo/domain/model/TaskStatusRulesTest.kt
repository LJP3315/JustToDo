package com.lyon.justtodo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 任务状态机规则（BR-4.1）的纯函数测试。 */
class TaskStatusRulesTest {

    @Test
    fun canTransition_allowsOnlyFourLegalTransitions() {
        // 0→1、0→2、1→2、2→1
        assertTrue(TaskStatusRules.canTransition(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS))
        assertTrue(TaskStatusRules.canTransition(TaskStatus.NOT_STARTED, TaskStatus.COMPLETED))
        assertTrue(TaskStatusRules.canTransition(TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED))
        assertTrue(TaskStatusRules.canTransition(TaskStatus.COMPLETED, TaskStatus.IN_PROGRESS))
    }

    @Test
    fun canTransition_rejectsSameStateBackwardAndUnknown() {
        assertFalse(TaskStatusRules.canTransition(TaskStatus.NOT_STARTED, TaskStatus.NOT_STARTED))
        assertFalse(TaskStatusRules.canTransition(TaskStatus.IN_PROGRESS, TaskStatus.IN_PROGRESS))
        assertFalse(TaskStatusRules.canTransition(TaskStatus.COMPLETED, TaskStatus.COMPLETED))
        // 进行中不能回到未开始（BR-4.1）
        assertFalse(TaskStatusRules.canTransition(TaskStatus.IN_PROGRESS, TaskStatus.NOT_STARTED))
        // 已完成不能回到未开始，只能重开为进行中
        assertFalse(TaskStatusRules.canTransition(TaskStatus.COMPLETED, TaskStatus.NOT_STARTED))
        // 不认识的取值一律非法
        assertFalse(TaskStatusRules.canTransition(99, TaskStatus.COMPLETED))
        assertFalse(TaskStatusRules.canTransition(TaskStatus.NOT_STARTED, 99))
    }

    @Test
    fun toggleTarget_completedReopensToInProgress() {
        assertEquals(TaskStatus.COMPLETED, TaskStatusRules.toggleTarget(TaskStatus.NOT_STARTED))
        assertEquals(TaskStatus.COMPLETED, TaskStatusRules.toggleTarget(TaskStatus.IN_PROGRESS))
        assertEquals(TaskStatus.IN_PROGRESS, TaskStatusRules.toggleTarget(TaskStatus.COMPLETED))
    }

    @Test
    fun allowedTargets_listsLegalTargetsForEachStatus() {
        assertEquals(
            setOf(TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED),
            TaskStatusRules.allowedTargets(TaskStatus.NOT_STARTED),
        )
        assertEquals(setOf(TaskStatus.COMPLETED), TaskStatusRules.allowedTargets(TaskStatus.IN_PROGRESS))
        assertEquals(setOf(TaskStatus.IN_PROGRESS), TaskStatusRules.allowedTargets(TaskStatus.COMPLETED))
        assertTrue(TaskStatusRules.allowedTargets(99).isEmpty())
    }

    @Test
    fun labelOf_usesChineseLabelsWithFallback() {
        assertEquals("未开始", TaskStatusRules.labelOf(TaskStatus.NOT_STARTED))
        assertEquals("进行中", TaskStatusRules.labelOf(TaskStatus.IN_PROGRESS))
        assertEquals("已完成", TaskStatusRules.labelOf(TaskStatus.COMPLETED))
        assertEquals("未知状态", TaskStatusRules.labelOf(99))
    }

    @Test
    fun allStatuses_inDisplayOrder() {
        assertEquals(
            listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED),
            TaskStatusRules.ALL_STATUSES,
        )
    }
}
