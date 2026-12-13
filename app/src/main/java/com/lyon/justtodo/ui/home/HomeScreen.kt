package com.lyon.justtodo.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyon.justtodo.domain.model.Task
import com.lyon.justtodo.domain.model.TaskStatus
import com.lyon.justtodo.ui.permission.NotificationPermissionBanner
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.JustToDoTheme
import com.lyon.justtodo.ui.theme.Pink
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub
import com.lyon.justtodo.ui.theme.Violet

/** 列表筛选条件。 */
enum class Filter(val label: String) {
    ALL("全部"),
    ACTIVE("进行中"),
    DONE("已完成"),
}

/** 标题最大长度，与需求文档表 6-2 的 1～50 字约束保持一致。 */
private const val MAX_TITLE_LENGTH = 50

/**
 * 首页：把 ViewModel 里的数据库数据渲染成界面。
 *
 * 无状态内容放在 [HomeContent]，方便预览与后续做 UI 测试。
 *
 * @param showNotificationBanner 通知不可用时是否显示首页提示条
 * @param onNotificationSettingsClick 点击提示条「去设置」时打开系统通知设置
 * @param onOpenEditor 打开任务编辑页；入参为 null 表示新建，非空表示编辑对应任务
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    showNotificationBanner: Boolean = false,
    onNotificationSettingsClick: () -> Unit = {},
    onOpenEditor: (Long?) -> Unit = {},
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(Filter.ALL) }

    HomeContent(
        tasks = tasks,
        filter = filter,
        onFilterChange = { filter = it },
        onAdd = viewModel::addTask,
        onToggle = viewModel::toggleTask,
        onDelete = viewModel::deleteTask,
        showNotificationBanner = showNotificationBanner,
        onNotificationSettingsClick = onNotificationSettingsClick,
        onOpenEditor = onOpenEditor,
    )
}

/**
 * 首页无状态内容。
 *
 * @param tasks 已按首页默认顺序排好的任务（来自数据库）
 * @param filter 当前筛选条件
 * @param onAdd 新增任务（入参为标题）
 * @param onToggle 切换完成状态（入参为任务 id）
 * @param onDelete 删除任务（入参为任务 id）
 * @param showNotificationBanner 通知不可用时显示常驻提示条
 * @param onNotificationSettingsClick 提示条「去设置」的点击回调
 * @param onOpenEditor 打开任务编辑页；入参为 null 表示新建，非空表示编辑对应任务
 */
@Composable
fun HomeContent(
    tasks: List<Task>,
    filter: Filter,
    onFilterChange: (Filter) -> Unit,
    onAdd: (String) -> Unit,
    onToggle: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    showNotificationBanner: Boolean = false,
    onNotificationSettingsClick: () -> Unit = {},
    onOpenEditor: (Long?) -> Unit = {},
) {
    var input by remember { mutableStateOf("") }

    val doneCount = tasks.count { it.isCompleted }
    val visible = when (filter) {
        Filter.ALL -> tasks
        Filter.ACTIVE -> tasks.filter { !it.isCompleted }
        Filter.DONE -> tasks.filter { it.isCompleted }
    }

    fun addTask() {
        val text = input.trim()
        if (text.isNotEmpty()) {
            onAdd(text)
            input = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        Header(done = doneCount, total = tasks.size)

        // 通知权限被拒/被关闭时的常驻提示条（BR-3.8）
        if (showNotificationBanner) {
            NotificationPermissionBanner(
                onOpenSettings = onNotificationSettingsClick,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        // 筛选
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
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

        // 列表
        Box(modifier = Modifier.weight(1f)) {
            if (visible.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        // 底部留出悬浮按钮的高度，最后一条任务不会被遮住
                        start = 20.dp, end = 20.dp, top = 4.dp, bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { it.id }) { task ->
                        TaskItem(
                            task = task,
                            onToggle = { onToggle(task.id) },
                            onEdit = { onOpenEditor(task.id) },
                            onDelete = { onDelete(task.id) }
                        )
                    }
                }
            }

            // 新建任务入口：快速输入栏只填标题，完整表单从这里进入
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
        }

        InputBar(
            value = input,
            onValueChange = { if (it.length <= MAX_TITLE_LENGTH) input = it },
            onAdd = ::addTask
        )
    }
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
 * 点击卡片进入编辑页；点击左侧圆圈切换完成状态；右侧保留编辑与删除入口，
 * 让两种操作都有明确的图标提示，不依赖长按等隐藏手势。
 */
@Composable
private fun TaskItem(
    task: Task,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val titleColor by animateColorAsState(
        if (task.isCompleted) TextSub else TextMain, label = "titleColor"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onEdit)
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 单独给圆圈加点击，避免和整行的「打开编辑页」冲突
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggle)
            ) {
                CheckCircle(checked = task.isCompleted)
            }
            Spacer(Modifier.size(14.dp))
            Text(
                text = task.title,
                color = titleColor,
                fontSize = 16.sp,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp)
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
    }
}

@Composable
private fun CheckCircle(checked: Boolean) {
    val bg by animateColorAsState(if (checked) Indigo else Color.Transparent, label = "bg")
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(bg)
            .border(
                BorderStroke(2.dp, if (checked) Indigo else Color(0xFFCFCEE3)),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🌿", fontSize = 48.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "这里空空的",
            color = TextMain,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )
        Text(
            "在下方添加一件想做的事吧",
            color = TextSub,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun InputBar(value: String, onValueChange: (String) -> Unit, onAdd: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Bg)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text("添加新的待办…", color = TextSub) },
            singleLine = true,
            shape = RoundedCornerShape(50),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = CardBg,
                unfocusedContainerColor = CardBg,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = Indigo,
                focusedTextColor = TextMain,
                unfocusedTextColor = TextMain
            ),
            modifier = Modifier
                .weight(1f)
                .shadow(2.dp, RoundedCornerShape(50))
        )
        Spacer(Modifier.size(12.dp))
        Box(
            modifier = Modifier
                .size(54.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Indigo, Violet)))
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "添加",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/** 预览使用假数据，不触发数据库；真机运行时数据来自 Room。 */
@Preview(showBackground = true)
@Composable
private fun HomeContentPreview() {
    JustToDoTheme {
        HomeContent(
            tasks = listOf(
                Task(id = 1, title = "完成今天的家教备课"),
                Task(id = 2, title = "刷一道 LeetCode", status = TaskStatus.IN_PROGRESS),
                Task(id = 3, title = "读 30 分钟书", status = TaskStatus.COMPLETED),
            ),
            filter = Filter.ALL,
            onFilterChange = {},
            onAdd = {},
            onToggle = {},
            onDelete = {},
            onOpenEditor = {},
        )
    }
}
