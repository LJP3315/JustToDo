package com.lyon.justtodo.notification

import com.lyon.justtodo.domain.model.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 前台提醒事件通道：广播接收器把到点的任务放进来，界面观察到后弹出对话框。
 *
 * 同一时刻只保留最新一条提醒；对话框关闭或用户操作后调用 [dismiss] 清空。
 */
object ForegroundReminderBus {

    private val _task = MutableStateFlow<Task?>(null)

    /** 当前等待界面展示的提醒任务；null 表示没有。 */
    val task: StateFlow<Task?> = _task.asStateFlow()

    fun show(task: Task) {
        _task.value = task
    }

    fun dismiss() {
        _task.value = null
    }
}
