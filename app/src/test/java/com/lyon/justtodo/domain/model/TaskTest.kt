package com.lyon.justtodo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 领域模型：状态判定与默认值，纯 JVM，不依赖 Android。 */
class TaskTest {

    @Test
    fun isCompleted_onlyWhenStatusCompleted() {
        assertTrue(Task(id = 1, title = "已完成", status = TaskStatus.COMPLETED).isCompleted)
        assertFalse(Task(id = 1, title = "进行中", status = TaskStatus.IN_PROGRESS).isCompleted)
        assertFalse(Task(id = 1, title = "未开始").isCompleted)
    }

    @Test
    fun defaults_areMediumPriorityWithoutDueDate() {
        val task = Task(id = 1, title = "新任务")

        assertEquals(TaskStatus.NOT_STARTED, task.status)
        assertEquals(Task.PRIORITY_MEDIUM, task.priority)
        assertNull(task.dueAt)
        assertEquals(0L, task.categoryId)
    }
}
