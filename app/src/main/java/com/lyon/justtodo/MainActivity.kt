package com.lyon.justtodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyon.justtodo.ui.theme.JustToDoTheme

// 界面配色常量（克制、清晰的浅色秩序感）
private val BgCanvas = Color(0xFFF7F8FA)
private val CardSurface = Color(0xFFFFFFFF)
private val InkPrimary = Color(0xFF181B20)
private val InkSecondary = Color(0xFF6B7280)
private val AccentBlue = Color(0xFF2563EB)
private val AccentSoft = Color(0xFFEFF6FF)
private val BorderSubtle = Color(0xFFE5E7EB)
private val DoneTint = Color(0xFF9CA3AF)

enum class TaskPriority(val label: String, val badgeColor: Color) {
    HIGH("高优先", Color(0xFFDC2626)),
    MEDIUM("常规", Color(0xFF2563EB)),
    LOW("低优先", Color(0xFF059669))
}

data class TodoItem(
    val id: Int,
    val title: String,
    val tag: String,
    val timeHint: String,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val isDone: Boolean = false
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JustToDoTheme {
                JustToDoScreen(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JustToDoScreen(modifier: Modifier = Modifier) {
    val initialTasks = remember {
        listOf(
            TodoItem(1, "梳理今日核心清单与时间块", "秩序", "09:00", TaskPriority.HIGH, isDone = true),
            TodoItem(2, "完成算法题解与复盘记录", "学习", "14:00", TaskPriority.HIGH, isDone = false),
            TodoItem(3, "重构列表状态与交互动画", "开发", "16:30", TaskPriority.MEDIUM, isDone = false),
            TodoItem(4, "晚间力量训练与拉伸放松", "健康", "19:30", TaskPriority.LOW, isDone = false)
        )
    }

    val tasks = remember { mutableStateListOf<TodoItem>().apply { addAll(initialTasks) } }
    val categories = listOf("全部", "学习", "开发", "健康", "秩序")
    var selectedCategory by remember { mutableStateOf("全部") }
    var showAddSheet by remember { mutableStateOf(false) }
    var nextId by remember { mutableStateOf(5) }

    val totalCount = tasks.size
    val doneCount = tasks.count { it.isDone }
    val progressTarget = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        label = "progressAnimation"
    )

    val filteredTasks = remember(tasks.toList(), selectedCategory) {
        val base = if (selectedCategory == "全部") {
            tasks.toList()
        } else {
            tasks.filter { it.tag == selectedCategory }
        }
        // 未完成排前，已完成沉底，保持视觉整洁
        base.sortedBy { it.isDone }
    }

    Scaffold(
        modifier = modifier,
        containerColor = BgCanvas,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = AccentBlue,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "添加任务",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 18.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                HeaderSection(
                    doneCount = doneCount,
                    totalCount = totalCount,
                    progress = animatedProgress
                )
            }

            item(key = "filters") {
                CategoryFilterRow(
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it }
                )
            }

            if (filteredTasks.isEmpty()) {
                item(key = "empty") {
                    EmptyTaskCard(category = selectedCategory)
                }
            } else {
                items(
                    items = filteredTasks,
                    key = { it.id }
                ) { item ->
                    TodoTaskCard(
                        item = item,
                        onToggleDone = {
                            val idx = tasks.indexOfFirst { it.id == item.id }
                            if (idx != -1) {
                                tasks[idx] = tasks[idx].copy(isDone = !tasks[idx].isDone)
                            }
                        },
                        onDelete = {
                            tasks.removeAll { it.id == item.id }
                        }
                    )
                }
            }
        }

        if (showAddSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showAddSheet = false },
                sheetState = sheetState,
                containerColor = CardSurface,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                AddTaskSheetContent(
                    categories = categories.filter { it != "全部" },
                    onDismiss = { showAddSheet = false },
                    onConfirm = { title, tag, timeHint, priority ->
                        tasks.add(
                            0,
                            TodoItem(
                                id = nextId++,
                                title = title.trim(),
                                tag = tag,
                                timeHint = timeHint.ifBlank { "随时" },
                                priority = priority,
                                isDone = false
                            )
                        )
                        showAddSheet = false
                    }
                )
            }
        }
    }
}

@Composable
private fun HeaderSection(
    doneCount: Int,
    totalCount: Int,
    progress: Float
) {
    val percentText = "${(progress * 100).toInt()}%"

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = "JustToDo",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "少即是多，专注眼前这一步",
                    fontSize = 14.sp,
                    color = InkSecondary
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AccentSoft
            ) {
                Text(
                    text = "$doneCount / $totalCount 已完成",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentBlue
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = CardSurface,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "今日推进度",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = InkPrimary
                    )
                    Text(
                        text = percentText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentBlue
                    )
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = AccentBlue,
                    trackColor = AccentSoft
                )
            }
        }
    }
}

@Composable
private fun CategoryFilterRow(
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories) { category ->
            val selected = category == selectedCategory
            FilterChip(
                selected = selected,
                onClick = { onSelectCategory(category) },
                label = {
                    Text(
                        text = category,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = CardSurface,
                    labelColor = InkSecondary,
                    selectedContainerColor = AccentBlue,
                    selectedLabelColor = Color.White
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = BorderSubtle,
                    selectedBorderColor = AccentBlue
                )
            )
        }
    }
}

@Composable
private fun TodoTaskCard(
    item: TodoItem,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit
) {
    val cardBg by animateColorAsState(
        targetValue = if (item.isDone) Color(0xFFFAFAFB) else CardSurface,
        label = "cardBg"
    )
    val titleColor by animateColorAsState(
        targetValue = if (item.isDone) DoneTint else InkPrimary,
        label = "titleColor"
    )
    val checkBg by animateColorAsState(
        targetValue = if (item.isDone) AccentBlue else Color.Transparent,
        label = "checkBg"
    )
    val checkBorder by animateColorAsState(
        targetValue = if (item.isDone) AccentBlue else Color(0xFFD1D5DB),
        label = "checkBorder"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onToggleDone() },
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(checkBg)
                    .then(
                        if (!item.isDone) {
                            Modifier.background(Color.Transparent)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = CircleShape,
                    color = checkBg,
                    border = BorderStroke(1.8.dp, checkBorder)
                ) {
                    if (item.isDone) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "已完成",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (item.isDone) DoneTint else item.priority.badgeColor)
                    )

                    Text(
                        text = item.tag,
                        fontSize = 12.sp,
                        color = if (item.isDone) DoneTint else InkSecondary
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = if (item.isDone) DoneTint else InkSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = item.timeHint,
                            fontSize = 12.sp,
                            color = if (item.isDone) DoneTint else InkSecondary
                        )
                    }
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "删除任务",
                    tint = Color(0xFF9CA3AF),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyTaskCard(category: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (category == "全部") "当前没有待办任务" else "“$category”下暂无任务",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = InkPrimary
            )
            Text(
                text = "点击右下角 + 号添加一件要做的事",
                fontSize = 13.sp,
                color = InkSecondary
            )
        }
    }
}

@Composable
private fun AddTaskSheetContent(
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, tag: String, timeHint: String, priority: TaskPriority) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf(categories.firstOrNull() ?: "学习") }
    var timeHint by remember { mutableStateOf("") }
    var selectedPriority by remember { mutableStateOf(TaskPriority.MEDIUM) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "新建任务",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = InkPrimary
        )

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("输入要完成的任务...", color = InkSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentBlue,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = InkPrimary,
                unfocusedTextColor = InkPrimary
            )
        )

        OutlinedTextField(
            value = timeHint,
            onValueChange = { timeHint = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("时间提示（可选，如 15:00 或 今晚）", color = InkSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentBlue,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = InkPrimary,
                unfocusedTextColor = InkPrimary
            )
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "分类",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = InkSecondary
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { tag ->
                    val active = tag == selectedTag
                    FilterChip(
                        selected = active,
                        onClick = { selectedTag = tag },
                        label = { Text(tag) },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentSoft,
                            selectedLabelColor = AccentBlue
                        )
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "优先级",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = InkSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskPriority.entries.forEach { priority ->
                    val active = priority == selectedPriority
                    FilterChip(
                        selected = active,
                        onClick = { selectedPriority = priority },
                        label = { Text(priority.label) },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = priority.badgeColor.copy(alpha = 0.12f),
                            selectedLabelColor = priority.badgeColor
                        )
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BgCanvas,
                    contentColor = InkPrimary
                )
            ) {
                Text("取消")
            }
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onConfirm(title, selectedTag, timeHint, selectedPriority)
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = Color.White,
                    disabledContainerColor = BorderSubtle,
                    disabledContentColor = InkSecondary
                )
            ) {
                Text("添加任务", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun JustToDoPreview() {
    JustToDoTheme {
        JustToDoScreen(modifier = Modifier.fillMaxSize())
    }
}