package com.lyon.justtodo.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyon.justtodo.domain.model.TaskStats
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub

/** 点击首页统计卡进入的快捷筛选视图（T44）。 */
enum class QuickFilter(val label: String) {
    TODAY("今日待办"),
    OVERDUE("逾期"),
    WEEK("本周到期"),
}

/**
 * 首页/统计页共用的三张统计卡：今日待办、逾期、本周完成率（T43 / P5）。
 *
 * 页面必须标注统计口径（BR-4.5），定义说明固定显示在卡片下方。
 * 传入 [onSelect] 时卡片可点击，选中项用描边高亮。
 */
@Composable
fun TaskStatsCards(
    stats: TaskStats,
    modifier: Modifier = Modifier,
    selected: QuickFilter? = null,
    onSelect: ((QuickFilter) -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatCard(
                label = "今日待办",
                value = stats.todayDueCount.toString(),
                valueColor = TextMain,
                selected = selected == QuickFilter.TODAY,
                onClick = onSelect?.let { { it(QuickFilter.TODAY) } },
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "逾期",
                value = stats.overdueCount.toString(),
                valueColor = if (stats.overdueCount > 0) MaterialTheme.colorScheme.error else TextMain,
                selected = selected == QuickFilter.OVERDUE,
                onClick = onSelect?.let { { it(QuickFilter.OVERDUE) } },
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "本周完成率",
                value = "${stats.weekCompletionRatePercent}%",
                valueColor = Indigo,
                selected = selected == QuickFilter.WEEK,
                onClick = onSelect?.let { { it(QuickFilter.WEEK) } },
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "口径：今日待办＝今日到期任务（含已完成）；逾期＝未完成且已过到期时间；" +
                "本周完成率＝本周到期任务中已完成的数量÷本周到期任务数",
            color = TextSub,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    valueColor: Color,
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val clickModifier = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        shape = shape,
        color = if (selected) Indigo.copy(alpha = 0.10f) else CardBg,
        shadowElevation = if (onClick != null) 2.dp else 0.dp,
        border = if (selected) BorderStroke(1.5.dp, Indigo) else null,
        modifier = modifier.then(clickModifier),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                color = valueColor,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                color = TextSub,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
    }
}
