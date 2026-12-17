package com.lyon.justtodo.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskStatsCalculator
import com.lyon.justtodo.ui.home.HomeViewModel
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 统计页（P5）：复用首页 ViewModel 的任务列表，实时计算统计数据（T43）。
 *
 * 统计定义与首页统计卡保持一致（BR-4.5）：
 * - 今日待办：到期时间落在今天的任务数（含已完成，与首页「今日待办」视图条数一致）；
 * - 逾期：未完成且到期时间早于当前时刻的任务数；
 * - 本周完成率：本周到期任务中已完成的比例（分子是分母的子集，恒 ≤ 100%，不含上周逾期）。
 */
@Composable
fun StatsScreen(homeViewModel: HomeViewModel) {
    val tasks by homeViewModel.tasks.collectAsStateWithLifecycle()
    val categories by homeViewModel.categories.collectAsStateWithLifecycle()

    // 每分钟刷新一次「现在」，让逾期与今日统计在页面停留时保持准确。
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val stats = remember(tasks, nowMillis) { TaskStatsCalculator.calculate(tasks, nowMillis) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "统计",
                color = TextMain,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "今日待办、逾期与本周完成率",
                color = TextSub,
                fontSize = 14.sp,
            )
        }

        TaskStatsCards(stats = stats)

        CategoryCompletionCard(tasks = tasks, categories = categories)
    }
}

/** 按分类统计完成情况：已完成数 / 总数 与完成进度条。 */
@Composable
private fun CategoryCompletionCard(
    tasks: List<Task>,
    categories: List<Category>,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "按分类完成情况",
                color = TextMain,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (categories.isEmpty()) {
                Text(text = "暂无分类", color = TextSub, fontSize = 12.sp)
            } else {
                categories.forEach { category ->
                    val categoryTasks = tasks.filter { it.categoryId == category.id }
                    val total = categoryTasks.size
                    val completed = categoryTasks.count { it.isCompleted }
                    val percent = if (total == 0) 0 else (completed * 100.0 / total).roundToInt()
                    val color = Color(category.color)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = category.name,
                                color = TextMain,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$completed / $total 已完成",
                                color = TextSub,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$percent%",
                                color = Indigo,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = Indigo,
                            trackColor = Indigo.copy(alpha = 0.12f),
                        )
                    }
                }
            }
        }
    }
}
