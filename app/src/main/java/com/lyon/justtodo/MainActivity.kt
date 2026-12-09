package com.lyon.justtodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.lyon.justtodo.ui.theme.JustToDoTheme

// ---------- 配色 ----------
private val Indigo = Color(0xFF5B5BD6)
private val Violet = Color(0xFF8E6CF0)
private val Pink = Color(0xFFFF8FB1)
private val Bg = Color(0xFFF6F5FB)
private val CardBg = Color.White
private val TextMain = Color(0xFF23223A)
private val TextSub = Color(0xFF8A89A6)

// ---------- 数据 ----------
data class Task(val id: Int, val title: String, val done: Boolean = false)

enum class Filter(val label: String) {
    ALL("全部"), ACTIVE("进行中"), DONE("已完成")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JustToDoTheme {
                JustToDoScreen()
            }
        }
    }
}

@Composable
fun JustToDoScreen() {
    val tasks = remember {
        mutableStateListOf(
            Task(1, "完成今天的家教备课"),
            Task(2, "刷一道 LeetCode"),
            Task(3, "读 30 分钟书", done = true),
        )
    }
    var nextId by remember { mutableIntStateOf(4) }
    var input by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(Filter.ALL) }

    val doneCount = tasks.count { it.done }
    val visible = when (filter) {
        Filter.ALL -> tasks.toList()
        Filter.ACTIVE -> tasks.filter { !it.done }
        Filter.DONE -> tasks.filter { it.done }
    }

    fun addTask() {
        val text = input.trim()
        if (text.isNotEmpty()) {
            tasks.add(0, Task(nextId++, text))
            input = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        Header(done = doneCount, total = tasks.size)

        // 筛选
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Filter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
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
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { it.id }) { task ->
                        TaskItem(
                            task = task,
                            onToggle = {
                                val i = tasks.indexOfFirst { it.id == task.id }
                                if (i >= 0) tasks[i] = tasks[i].copy(done = !tasks[i].done)
                            },
                            onDelete = { tasks.removeAll { it.id == task.id } }
                        )
                    }
                }
            }
        }

        InputBar(
            value = input,
            onValueChange = { input = it },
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

@Composable
private fun TaskItem(task: Task, onToggle: () -> Unit, onDelete: () -> Unit) {
    val titleColor by animateColorAsState(
        if (task.done) TextSub else TextMain, label = "titleColor"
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
                .clickable(onClick = onToggle)
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckCircle(checked = task.done)
            Spacer(Modifier.size(14.dp))
            Text(
                text = task.title,
                color = titleColor,
                fontSize = 16.sp,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp)
            )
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

@Preview(showBackground = true)
@Composable
fun JustToDoPreview() {
    JustToDoTheme {
        JustToDoScreen()
    }
}