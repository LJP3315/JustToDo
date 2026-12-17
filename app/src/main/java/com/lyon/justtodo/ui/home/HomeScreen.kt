package com.lyon.justtodo.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyon.justtodo.domain.model.Category
import com.lyon.justtodo.domain.model.CategoryCount
import com.lyon.justtodo.domain.model.RepeatRule
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskStatsCalculator
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.domain.model.TaskStatusRules
import com.lyon.justtodo.ui.permission.NotificationPermissionBanner
import com.lyon.justtodo.ui.stats.QuickFilter
import com.lyon.justtodo.ui.stats.TaskStatsCards
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.JustToDoTheme
import com.lyon.justtodo.ui.theme.Pink
import com.lyon.justtodo.ui.theme.PriorityStyle
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub
import com.lyon.justtodo.ui.theme.Violet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 首页：把 ViewModel 里的数据库数据渲染成界面。
 *
 * 无状态内容放在 [HomeContent]，方便预览与后续做 UI 测试。
 * 删除采用软删除，删除后弹出 5 秒可撤销的 Snackbar（BR-1.6）。
 *
 * @param showNotificationBanner 通知不可用时是否显示首页提示条
 * @param onNotificationSettingsClick 点击提示条「去设置」时打开系统通知设置
 * @param onOpenEditor 打开任务编辑页；入参为 null 表示新建，非空表示编辑对应任务
 * @param onOpenCategoryManagement 打开分类管理页（筛选条末尾「管理」入口）
 * @param onOpenDetail 打开任务详情页（T40，点击任务卡片）
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    showNotificationBanner: Boolean = false,
    onNotificationSettingsClick: () -> Unit = {},
    onOpenEditor: (Long?) -> Unit = {},
    onOpenCategoryManagement: () -> Unit = {},
    onOpenDetail: (Long) -> Unit = {},
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val categoriesWithCount by viewModel.categoriesWithCount.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(Filter.ALL) }
    var quickFilter by remember { mutableStateOf<QuickFilter?>(null) }
    // -1 表示「全部」；用 Long 哨兵方便 rememberSaveable 在配置变更后恢复。
    var selectedCategoryId by rememberSaveable { mutableLongStateOf(ALL_CATEGORIES) }
    val selectedCategory = selectedCategoryId.takeIf { it != ALL_CATEGORIES }
    // 勾选已完成任务时先确认重开（BR-4.4），确认前不写库。
    var reopenCandidate by remember { mutableStateOf<Task?>(null) }

    // 当前选中的分类被删除后回退到「全部」；
    // 列表首次发射前（初始空列表）不能清空，避免恢复的选择被误重置。
    LaunchedEffect(categoriesWithCount, selectedCategoryId) {
        if (selectedCategory != null &&
            categoriesWithCount.isNotEmpty() &&
            categoriesWithCount.none { it.id == selectedCategory }
        ) {
            selectedCategoryId = ALL_CATEGORIES
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // 每次删除递增；旧 Snackbar 的 5 秒计时器据此失效，避免误关掉后来的提示。
    var undoGeneration by remember { mutableLongStateOf(0L) }

    val deleteWithUndo: (Long) -> Unit = { id ->
        val title = tasks.firstOrNull { it.id == id }?.title ?: "任务"
        viewModel.deleteTask(id)
        undoGeneration += 1
        val generation = undoGeneration
        // 新删除立即顶掉上一条提示，避免 Material3 的 Snackbar 排队导致
        // 第二条提示只剩很短的展示时间。
        snackbarHostState.currentSnackbarData?.dismiss()
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "已删除「$title」",
                actionLabel = "撤销",
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreTask(id)
            }
        }
        // Material3 没有精确 5 秒的时长选项，用 Indefinite + 手动 dismiss 满足 BR-1.6。
        scope.launch {
            delay(UNDO_WINDOW_MILLIS)
            if (generation == undoGeneration) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
    }

    HomeContent(
        tasks = tasks,
        categories = categories,
        filter = filter,
        onFilterChange = { filter = it },
        onToggle = { id ->
            val task = tasks.firstOrNull { it.id == id }
            when {
                task == null -> Unit
                task.isCompleted -> reopenCandidate = task
                else -> viewModel.setStatus(id, TaskStatus.COMPLETED)
            }
        },
        onDelete = deleteWithUndo,
        showNotificationBanner = showNotificationBanner,
        onNotificationSettingsClick = onNotificationSettingsClick,
        onOpenEditor = onOpenEditor,
        onOpenDetail = onOpenDetail,
        snackbarHostState = snackbarHostState,
        categoriesWithCount = categoriesWithCount,
        selectedCategoryId = selectedCategory,
        onCategorySelect = { selectedCategoryId = it ?: ALL_CATEGORIES },
        onOpenCategoryManagement = onOpenCategoryManagement,
        quickFilter = quickFilter,
        onQuickFilterChange = { quickFilter = it },
        onStatusChange = { id, status -> viewModel.setStatus(id, status) },
    )

    // 重开确认（BR-4.4）：已完成任务再次勾选时先确认，确认后清空完成时间。
    reopenCandidate?.let { task ->
        AlertDialog(
            onDismissRequest = { reopenCandidate = null },
            containerColor = CardBg,
            title = { Text(text = "重开任务？", color = TextMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "「${task.title}」将重开为进行中，完成时间会被清空，并新增一条重开记录。",
                    color = TextSub,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        reopenCandidate = null
                        viewModel.setStatus(task.id, TaskStatus.IN_PROGRESS)
                    }
                ) {
                    Text(text = "重开", color = Indigo, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { reopenCandidate = null }) {
                    Text(text = "取消", color = TextSub)
                }
            },
        )
    }
}

/**
 * 首页无状态内容。
 *
 * 「全部」视图把未完成任务放在上方，已完成任务收进底部折叠区；
 * 状态筛选与统计卡快捷筛选（今日待办／逾期／本周到期）可以叠加使用。
 *
 * @param tasks 已按首页默认顺序排好的任务（来自数据库）
 * @param categories 分类列表，用于列表项的分类标签
 * @param filter 当前状态筛选条件（全部／未完成／进行中／已完成）
 * @param onFilterChange 状态筛选变化回调
 * @param onToggle 点击左侧圆圈：未完成 → 已完成；已完成由外层确认重开（入参为任务 id）
 * @param onDelete 删除任务（入参为任务 id）
 * @param showNotificationBanner 通知不可用时显示常驻提示条
 * @param onNotificationSettingsClick 提示条「去设置」的点击回调
 * @param onOpenEditor 打开任务编辑页；入参为 null 表示新建，非空表示编辑对应任务
 * @param onOpenDetail 打开任务详情页（点击任务卡片）
 * @param snackbarHostState 删除撤销 Snackbar 的宿主状态
 * @param categoriesWithCount 筛选条的分类及未完成数角标
 * @param selectedCategoryId 当前选中的分类 id；null 表示「全部」
 * @param onCategorySelect 选择分类（null 表示「全部」）
 * @param onOpenCategoryManagement 点击筛选条末尾「管理」进入分类管理页
 * @param quickFilter 统计卡快捷筛选；null 表示不筛选
 * @param onQuickFilterChange 快捷筛选变化回调
 * @param onStatusChange 按状态机切换指定任务的状态（长按菜单回调）
 */
@Composable
fun HomeContent(
    tasks: List<Task>,
    categories: List<Category>,
    filter: Filter,
    onFilterChange: (Filter) -> Unit,
    onToggle: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    showNotificationBanner: Boolean = false,
    onNotificationSettingsClick: () -> Unit = {},
    onOpenEditor: (Long?) -> Unit = {},
    onOpenDetail: (Long) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    categoriesWithCount: List<CategoryCount> = emptyList(),
    selectedCategoryId: Long? = null,
    onCategorySelect: (Long?) -> Unit = {},
    onOpenCategoryManagement: () -> Unit = {},
    quickFilter: QuickFilter? = null,
    onQuickFilterChange: (QuickFilter?) -> Unit = {},
    onStatusChange: (Long, Int) -> Unit = { _, _ -> },
) {
    var completedExpanded by rememberSaveable { mutableStateOf(false) }
    var statusSwitchTask by remember { mutableStateOf<Task?>(null) }

    // 每分钟刷新一次「现在」，让逾期标签和今天/明天文案在页面停留时也能保持准确。
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    // 统计卡始终按全部任务计算（T43），不受分类/状态筛选影响。
    val stats = remember(tasks, nowMillis) { TaskStatsCalculator.calculate(tasks, nowMillis) }

    // 分类筛选、快捷筛选与状态筛选是组合关系（T44）。
    val categoryFilteredTasks = if (selectedCategoryId == null) {
        tasks
    } else {
        tasks.filter { it.categoryId == selectedCategoryId }
    }
    val categorySelected = selectedCategoryId != null
    val doneCount = categoryFilteredTasks.count { it.isCompleted }
    val filteredTasks = TaskFilters.filter(
        tasks = categoryFilteredTasks,
        status = filter,
        quickFilter = quickFilter,
        nowMillis = nowMillis,
    )
    val activeTasks = filteredTasks.filter { !it.isCompleted }
    val completedTasks = filteredTasks.filter { it.isCompleted }
    val categoryById = remember(categories) { categories.associateBy { it.id } }

    val emptyTitle = when {
        filter == Filter.COMPLETED -> "还没有已完成的任务"
        filter == Filter.IN_PROGRESS -> "没有进行中的任务"
        quickFilter == QuickFilter.TODAY -> "今天没有到期的任务"
        quickFilter == QuickFilter.OVERDUE -> "没有逾期的任务"
        quickFilter == QuickFilter.WEEK -> "本周没有到期的任务"
        filter == Filter.UNFINISHED -> "没有未完成的任务"
        categorySelected -> "这个分类下还没有任务"
        else -> "这里空空的"
    }
    val emptySubtitle = when {
        filter == Filter.COMPLETED -> "完成一条任务后会出现在这里"
        filter == Filter.IN_PROGRESS -> "长按任务可将其切换为进行中"
        quickFilter == QuickFilter.TODAY -> "享受轻松的一天，或点右下角＋新建任务"
        quickFilter == QuickFilter.OVERDUE -> "所有任务都在按计划推进"
        quickFilter == QuickFilter.WEEK -> "本周暂无到期安排"
        filter == Filter.UNFINISHED -> "所有任务都完成了，休息一下吧"
        else -> "点右下角＋新建任务"
    }

    val renderTask: @Composable (Task, Modifier) -> Unit = { task, modifier ->
        TaskItem(
            task = task,
            category = categoryById[task.categoryId],
            nowMillis = nowMillis,
            modifier = modifier,
            onToggle = { onToggle(task.id) },
            onOpenDetail = { onOpenDetail(task.id) },
            onEdit = { onOpenEditor(task.id) },
            onDelete = { onDelete(task.id) },
            onLongClick = { statusSwitchTask = task },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        Header(done = doneCount, total = categoryFilteredTasks.size)

        // 通知权限被拒/被关闭时的常驻提示条（BR-3.8）
        if (showNotificationBanner) {
            NotificationPermissionBanner(
                onOpenSettings = onNotificationSettingsClick,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        // 统计卡片（T43）：点击进入今日待办／逾期／本周到期视图（T44）
        TaskStatsCards(
            stats = stats,
            selected = quickFilter,
            onSelect = { selected ->
                onCategorySelect(null)
                onFilterChange(Filter.ALL)
                onQuickFilterChange(if (quickFilter == selected) null else selected)
                completedExpanded = false
            },
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
        )

        // 分类筛选条：横向滚动的 Chips，「全部」固定在最前（FR-2）
        CategoryFilterBar(
            categories = categoriesWithCount,
            selectedCategoryId = selectedCategoryId,
            onSelect = onCategorySelect,
            onManage = onOpenCategoryManagement,
        )

        // 状态筛选：全部 / 未完成 / 进行中 / 已完成（BR-4.2）
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Filter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { onFilterChange(f) },
                    label = { Text(f.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Indigo,
                        selectedLabelColor = Color.White,
                        containerColor = CardBg,
                        labelColor = TextSub
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filter == f,
                        borderColor = Color(0xFFE4E3F0),
                        selectedBorderColor = Indigo
                    )
                )
            }
        }

        // 快捷筛选当前视图提示（T44）
        if (quickFilter != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${quickFilter.label} · 共 ${filteredTasks.size} 条",
                    color = Indigo,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onQuickFilterChange(null) }) {
                    Text(
                        text = "查看全部",
                        color = Indigo,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // 列表
        Box(modifier = Modifier.weight(1f)) {
            if (filteredTasks.isEmpty()) {
                EmptyState(title = emptyTitle, subtitle = emptySubtitle)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        // 底部留出悬浮按钮的高度，最后一条任务不会被遮住
                        start = 20.dp, end = 20.dp, top = 4.dp, bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (filter) {
                        Filter.ALL, Filter.UNFINISHED -> {
                            if (activeTasks.isEmpty()) {
                                item(key = "no-active-hint") { NoActiveHint() }
                            }
                            items(activeTasks, key = { it.id }) { task ->
                                renderTask(task, Modifier.animateItem())
                            }
                            if (completedTasks.isNotEmpty()) {
                                item(key = "completed-header") {
                                    CompletedHeader(
                                        count = completedTasks.size,
                                        expanded = completedExpanded,
                                        onToggle = { completedExpanded = !completedExpanded },
                                    )
                                }
                                if (completedExpanded) {
                                    items(completedTasks, key = { it.id }) { task ->
                                        renderTask(task, Modifier.animateItem())
                                    }
                                }
                            }
                        }

                        Filter.IN_PROGRESS -> items(activeTasks, key = { it.id }) { task ->
                            renderTask(task, Modifier.animateItem())
                        }

                        Filter.COMPLETED -> items(completedTasks, key = { it.id }) { task ->
                            renderTask(task, Modifier.animateItem())
                        }
                    }
                }
            }

            // 唯一的新建入口：打开完整编辑页
            FloatingActionButton(
                onClick = { onOpenEditor(null) },
                containerColor = Indigo,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "新建任务")
            }

            // 删除撤销提示：停在 FAB 上方，避免遮挡新建按钮
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
            )
        }
    }

    // 长按任务卡：按状态机列出合法目标状态（T41 / BR-4.1）
    statusSwitchTask?.let { task ->
        val targets = TaskStatusRules.allowedTargets(task.status)
            .sortedBy { TaskStatusRules.ALL_STATUSES.indexOf(it) }
        AlertDialog(
            onDismissRequest = { statusSwitchTask = null },
            containerColor = CardBg,
            title = { Text(text = "切换状态", color = TextMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "「${task.title}」当前：${TaskStatusRules.labelOf(task.status)}",
                        color = TextSub,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    targets.forEach { target ->
                        TextButton(
                            onClick = {
                                statusSwitchTask = null
                                onStatusChange(task.id, target)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = statusActionLabel(task.status, target),
                                color = if (target == TaskStatus.COMPLETED) Indigo else TextMain,
                                fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { statusSwitchTask = null }) {
                    Text(text = "取消", color = TextSub)
                }
            },
        )
    }
}

/** 长按状态菜单里的动作文案。 */
private fun statusActionLabel(from: Int, target: Int): String = when {
    from == TaskStatus.NOT_STARTED && target == TaskStatus.IN_PROGRESS -> "开始任务（进行中）"
    target == TaskStatus.COMPLETED -> "标记为已完成"
    from == TaskStatus.COMPLETED && target == TaskStatus.IN_PROGRESS -> "重开为进行中（清空完成时间）"
    else -> "切换为${TaskStatusRules.labelOf(target)}"
}

/**
 * 分类筛选条（T22）：横向滚动 Chips，首项「全部」，其后各分类带未完成数角标（BR-2.4）。
 * 末尾提供「管理」入口进入分类管理页（需求文档 7.2）。
 */
@Composable
private fun CategoryFilterBar(
    categories: List<CategoryCount>,
    selectedCategoryId: Long?,
    onSelect: (Long?) -> Unit,
    onManage: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 12.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryFilterChip(
            label = "全部",
            count = null,
            dotColor = null,
            selected = selectedCategoryId == null,
            onClick = { onSelect(null) },
        )
        categories.forEach { item ->
            CategoryFilterChip(
                label = item.name,
                count = item.activeCount,
                dotColor = Color(item.color),
                selected = selectedCategoryId == item.id,
                onClick = { onSelect(item.id) },
            )
        }
        TextButton(onClick = onManage) {
            Text(
                text = "管理",
                color = Indigo,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** 单个分类 Chip：分类色点 + 名称 + 未完成数角标。 */
@Composable
private fun CategoryFilterChip(
    label: String,
    count: Int?,
    dotColor: Color?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else dotColor)
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(label)
                if (count != null) {
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) Color.White.copy(alpha = 0.28f)
                                else Indigo.copy(alpha = 0.10f)
                            )
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = count.toString(),
                            color = if (selected) Color.White else Indigo,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Indigo,
            selectedLabelColor = Color.White,
            containerColor = CardBg,
            labelColor = TextSub,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Color(0xFFE4E3F0),
            selectedBorderColor = Indigo,
        ),
    )
}

@Composable
private fun Header(done: Int, total: Int) {
    val progress by animateFloatAsState(
        targetValue = if (total == 0) 0f else done.toFloat() / total,
        label = "progress"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(Brush.linearGradient(listOf(Indigo, Violet, Pink)))
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 22.dp)
    ) {
        Text(
            text = "JustToDo",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp
        )
        Text(
            text = "一件一件来，今天也很棒",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(Modifier.height(20.dp))

        // 进度卡片
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.2f))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (total > 0 && done == total) "全部完成 🎉" else "今日进度",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Text(
                    text = "$done / $total",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.3f),
            )
        }
    }
}

/**
 * 单条任务卡片。
 *
 * 点击卡片进入任务详情页；长按按状态机切换状态；点击左侧圆圈切换完成状态；
 * 右侧保留编辑与删除入口。
 * 标题下方显示优先级、分类与时间：未完成显示到期时间（逾期标红），
 * 已完成显示勾选时的实际完成时间。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskItem(
    task: Task,
    category: Category?,
    nowMillis: Long,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onOpenDetail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onLongClick: () -> Unit,
) {
    val titleColor by animateColorAsState(
        if (task.isCompleted) TextSub else TextMain, label = "titleColor"
    )
    val overdue = isOverdue(task.isCompleted, task.dueAt, nowMillis)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onOpenDetail, onLongClick = onLongClick)
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 单独给圆圈加点击，避免和整行的「打开详情页」冲突
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onToggle)
                ) {
                    CheckCircle(status = task.status)
                }
                Spacer(Modifier.size(14.dp))
                Text(
                    text = task.title,
                    color = titleColor,
                    fontSize = 16.sp,
                    fontWeight = if (task.status == TaskStatus.IN_PROGRESS) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Normal
                    },
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 6.dp),
                )
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "编辑",
                        tint = TextSub.copy(alpha = 0.7f)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "删除",
                        tint = TextSub.copy(alpha = 0.7f)
                    )
                }
            }
            // 详情标签单独占满卡片宽度并左对齐标题，避免被右侧编辑/删除按钮挤压换行。
            TaskMetaRow(
                task = task,
                category = category,
                overdue = overdue,
                nowMillis = nowMillis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 40.dp, end = 8.dp),
            )
        }
    }
}

/**
 * 优先级 + 分类 + 状态 + 时间。
 *
 * 用 [FlowRow] 而不是普通 Row：窄屏或分类名较长时，后面的标签会自动换到下一行，
 * 不会把「已逾期」挤成两行。
 * 未完成任务显示到期时间；已完成任务改为显示实际完成时间。
 */
@Composable
private fun TaskMetaRow(
    task: Task,
    category: Category?,
    overdue: Boolean,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (task.status == TaskStatus.IN_PROGRESS) {
            InProgressTag()
        }
        PriorityTag(priority = task.priority)
        // EF-1：定期任务显示重复规则，让用户一眼分辨一次性任务
        RepeatRule.parse(task.repeatRule)?.let { rule -> RepeatTag(rule.describe()) }
        if (category != null) {
            CategoryTag(category = category)
        }
        val completedAt = task.completedAt
        val dueAt = task.dueAt
        when {
            task.isCompleted && completedAt != null -> CompletionTag(completedAt, nowMillis)
            dueAt != null -> DueTag(dueAt = dueAt, overdue = overdue, nowMillis = nowMillis)
        }
    }
}

/** 定期任务标签：显示「每天」「每周一、周三」等规则描述（EF-1）。 */
@Composable
private fun RepeatTag(label: String) {
    Text(
        text = label,
        color = Violet,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Violet.copy(alpha = 0.10f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** 进行中任务的标签。 */
@Composable
private fun InProgressTag() {
    Text(
        text = "进行中",
        color = Indigo,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Indigo.copy(alpha = 0.10f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** 未完成任务的到期时间；逾期时追加红色标签。 */
@Composable
private fun DueTag(dueAt: Long, overdue: Boolean, nowMillis: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = formatDueText(dueAt, nowMillis),
            color = if (overdue) MaterialTheme.colorScheme.error else TextSub,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false,
        )
        if (overdue) {
            Spacer(Modifier.width(6.dp))
            OverdueTag()
        }
    }
}

/** 已完成任务的实际完成时间，勾选完成时由数据层写入。 */
@Composable
private fun CompletionTag(completedAt: Long, nowMillis: Long) {
    Text(
        text = "完成于 ${formatDueText(completedAt, nowMillis)}",
        color = TextSub,
        fontSize = 12.sp,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun PriorityTag(priority: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(PriorityStyle.colorOf(priority))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = PriorityStyle.labelOf(priority),
            color = TextSub,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun CategoryTag(category: Category) {
    val color = Color(category.color)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = category.name,
            color = TextSub,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 72.dp),
        )
    }
}

@Composable
private fun OverdueTag() {
    Text(
        text = "已逾期",
        color = MaterialTheme.colorScheme.error,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** 已完成区域的折叠标题。 */
@Composable
private fun CompletedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "completedArrow",
    )
    Column(modifier = Modifier.padding(top = 4.dp)) {
        HorizontalDivider(color = Color(0xFFE4E3F0))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "已完成",
                color = TextMain,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$count",
                color = TextSub,
                fontSize = 13.sp,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "收起已完成任务" else "展开已完成任务",
                tint = TextSub,
                modifier = Modifier.rotate(arrowRotation),
            )
        }
    }
}

/** 「全部」视图里没有进行中任务、但有已完成任务时的提示。 */
@Composable
private fun NoActiveHint() {
    Text(
        text = "没有进行中的任务",
        color = TextSub,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
    )
}

/** 三态勾选圆圈：未开始空心、进行中半实心、已完成实心并带对勾（T41）。 */
@Composable
private fun CheckCircle(status: Int) {
    val checked = status == TaskStatus.COMPLETED
    val inProgress = status == TaskStatus.IN_PROGRESS
    val bg by animateColorAsState(if (checked) Indigo else Color.Transparent, label = "bg")
    val borderColor by animateColorAsState(
        if (checked || inProgress) Indigo else Color(0xFFCFCEE3),
        label = "border",
    )
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(bg)
            .border(BorderStroke(2.dp, borderColor), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            checked -> Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )

            inProgress -> Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(Indigo.copy(alpha = 0.55f))
            )
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🌿", fontSize = 48.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            color = TextMain,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )
        Text(
            text = subtitle,
            color = TextSub,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/** 预览使用假数据，不触发数据库；真机运行时数据来自 Room。 */
@Preview(showBackground = true)
@Composable
private fun HomeContentPreview() {
    val now = System.currentTimeMillis()
    JustToDoTheme {
        HomeContent(
            tasks = listOf(
                Task(
                    id = 1,
                    title = "完成今天的家教备课",
                    priority = Task.PRIORITY_HIGH,
                    categoryId = 2,
                    dueAt = now + 3_600_000L,
                ),
                Task(
                    id = 2,
                    title = "刷一道 LeetCode",
                    status = TaskStatus.IN_PROGRESS,
                    priority = Task.PRIORITY_MEDIUM,
                    categoryId = 1,
                    dueAt = now - 3_600_000L,
                ),
                Task(
                    id = 3,
                    title = "读 30 分钟书",
                    status = TaskStatus.COMPLETED,
                    priority = Task.PRIORITY_LOW,
                    categoryId = 3,
                    dueAt = now - 86_400_000L,
                    completedAt = now - 3_600_000L,
                ),
            ),
            categories = listOf(
                Category(id = 1, name = "工作", color = 0xFF5B5BD6.toInt()),
                Category(id = 2, name = "学习", color = 0xFF8E6CF0.toInt()),
                Category(id = 3, name = "生活", color = 0xFFFF8FB1.toInt()),
            ),
            categoriesWithCount = listOf(
                CategoryCount(
                    category = Category(id = 1, name = "工作", color = 0xFF5B5BD6.toInt()),
                    activeCount = 1,
                    totalCount = 2,
                ),
                CategoryCount(
                    category = Category(id = 2, name = "学习", color = 0xFF8E6CF0.toInt()),
                    activeCount = 4,
                    totalCount = 5,
                ),
                CategoryCount(
                    category = Category(id = 3, name = "生活", color = 0xFFFF8FB1.toInt()),
                    activeCount = 1,
                    totalCount = 3,
                ),
            ),
            filter = Filter.ALL,
            onFilterChange = {},
            onToggle = {},
            onDelete = {},
            onOpenEditor = {},
            onOpenDetail = {},
            onStatusChange = { _, _ -> },
        )
    }
}

/** 「全部」分类哨兵值；真实分类 id 由数据库自增生成，始终为正数。 */
private const val ALL_CATEGORIES = -1L

/** 删除后的撤销窗口：5 秒（BR-1.6）。 */
private const val UNDO_WINDOW_MILLIS = 5_000L
