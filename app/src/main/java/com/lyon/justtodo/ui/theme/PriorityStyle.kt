package com.lyon.justtodo.ui.theme

import androidx.compose.ui.graphics.Color
import com.lyon.justtodo.domain.model.Task

/**
 * 优先级在界面上的统一颜色与文字。
 *
 * 编辑页的三档选择器和首页列表项的优先级标签共用这里，
 * 避免两处颜色或文案不一致（BR-1.4：颜色与文字同时表达）。
 */
object PriorityStyle {

    val Low: Color = Color(0xFF607D8B)
    val Medium: Color = Color(0xFFF57C00)
    val High: Color = Color(0xFFD32F2F)

    /** 未知值按「中」处理，避免脏数据导致界面异常。 */
    fun colorOf(priority: Int): Color = when (priority) {
        Task.PRIORITY_LOW -> Low
        Task.PRIORITY_HIGH -> High
        else -> Medium
    }

    fun labelOf(priority: Int): String = when (priority) {
        Task.PRIORITY_LOW -> "低"
        Task.PRIORITY_HIGH -> "高"
        else -> "中"
    }
}
