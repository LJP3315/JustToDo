package com.lyon.justtodo.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyon.justtodo.domain.model.CategoryCount
import com.lyon.justtodo.domain.model.CategoryRules
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub

/**
 * 分类管理页（P4，T20 / T21）。
 *
 * 列表显示颜色圆点、名称、未完成数与总任务数、上下移排序手柄；
 * 右上角「＋」新建分类；每行支持改名／改色、上移／下移与删除。
 * 删除自定义分类时先弹二次确认，确认后任务在同一事务内迁到「其他」。
 *
 * @param viewModel 分类管理 ViewModel
 * @param onBack 返回上一页
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagementScreen(
    viewModel: CategoryManagementViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearMessage()
    }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "分类管理",
                        color = TextMain,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = TextMain,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::openAddDialog) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "新建分类",
                            tint = Indigo,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Bg),
        ) {
            Text(
                text = "内置分类可改色、可排序，不可删除；删除自定义分类后，其任务将移至「${CategoryRules.FALLBACK_NAME}」",
                color = TextSub,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )

            when {
                !state.loaded -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Indigo)
                    }
                }

                state.categories.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "还没有分类，点右上角＋新建一个吧",
                            color = TextSub,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(
                            items = state.categories,
                            key = { _, item -> item.id },
                        ) { index, item ->
                            CategoryRow(
                                item = item,
                                canMoveUp = index > 0,
                                canMoveDown = index < state.categories.lastIndex,
                                onMoveUp = { viewModel.moveUp(item.id) },
                                onMoveDown = { viewModel.moveDown(item.id) },
                                onEdit = { viewModel.openEditDialog(item) },
                                onDelete = { viewModel.requestDelete(item) },
                            )
                        }
                    }
                }
            }
        }
    }

    state.editor?.let { editor ->
        CategoryEditorDialog(
            editor = editor,
            saving = state.saving,
            onNameChange = viewModel::onNameChange,
            onColorChange = viewModel::onColorChange,
            onDismiss = viewModel::dismissEditor,
            onConfirm = viewModel::confirmEditor,
        )
    }

    state.pendingDelete?.let { pending ->
        DeleteCategoryDialog(
            pending = pending,
            saving = state.saving,
            onDismiss = viewModel::dismissDelete,
            onConfirm = viewModel::confirmDelete,
        )
    }
}

/** 分类列表中的一行：颜色圆点、名称与计数、排序与编辑删除操作。 */
@Composable
private fun CategoryRow(
    item: CategoryCount,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val color = Color(item.color)
    val deletable = !item.isBuiltin && item.name != CategoryRules.FALLBACK_NAME

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.size(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        color = TextMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.isBuiltin) {
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (item.name == CategoryRules.FALLBACK_NAME) "兜底" else "内置",
                            color = TextSub,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Indigo.copy(alpha = 0.10f))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = "未完成 ${item.activeCount} · 共 ${item.totalCount} 个任务",
                    color = TextSub,
                    fontSize = 12.sp,
                )
            }
            // 排序手柄：上下移调整筛选条与列表顺序
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "上移 ${item.name}",
                    tint = if (canMoveUp) TextSub else TextSub.copy(alpha = 0.3f),
                )
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "下移 ${item.name}",
                    tint = if (canMoveDown) TextSub else TextSub.copy(alpha = 0.3f),
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "编辑 ${item.name}",
                    tint = TextSub,
                )
            }
            IconButton(onClick = onDelete, enabled = deletable) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除 ${item.name}",
                    tint = if (deletable) TextSub else TextSub.copy(alpha = 0.3f),
                )
            }
        }
    }
}

/**
 * 新建／编辑分类弹窗：名称输入（内置分类只读）+ 预设 8 色选择。
 * 名称校验失败时在输入框下方显示错误提示（AC-2.5）。
 */
@Composable
fun CategoryEditorDialog(
    editor: CategoryEditor,
    saving: Boolean,
    onNameChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        containerColor = CardBg,
        title = {
            Text(
                text = if (editor.isNew) "新建分类" else "编辑分类",
                color = TextMain,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = editor.name,
                    onValueChange = { value ->
                        // 输入阶段就限制在 10 字以内，避免超长名称进入保存流程
                        if (value.length <= CategoryRules.MAX_NAME_LENGTH) onNameChange(value)
                    },
                    label = { Text("分类名称") },
                    enabled = !editor.isBuiltin,
                    singleLine = true,
                    isError = editor.nameError != null,
                    supportingText = {
                        when {
                            editor.nameError != null -> Text(
                                text = editor.nameError,
                                color = MaterialTheme.colorScheme.error,
                            )

                            editor.isBuiltin -> Text(
                                text = "内置分类不可改名，可修改颜色",
                                color = TextSub,
                            )

                            else -> Text(
                                text = "1～${CategoryRules.MAX_NAME_LENGTH} 个字，不可与已有分类重名",
                                color = TextSub,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "颜色",
                    color = TextMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                ColorPresetGrid(
                    selectedColor = editor.color,
                    onSelect = onColorChange,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !saving) {
                Text(
                    text = if (editor.isNew) "创建" else "保存",
                    color = if (saving) TextSub else Indigo,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(text = "取消", color = TextSub)
            }
        },
    )
}

/** 预设 8 色选择器；当前颜色不在预设里（如兜底分类）时一并展示，避免选中态消失。 */
@Composable
private fun ColorPresetGrid(
    selectedColor: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = remember(selectedColor) {
        if (selectedColor in CategoryRules.COLOR_PRESETS) {
            CategoryRules.COLOR_PRESETS
        } else {
            listOf(selectedColor) + CategoryRules.COLOR_PRESETS
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        maxItemsInEachRow = 5,
    ) {
        colors.forEach { color ->
            val selected = color == selectedColor
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) TextMain else Color.White.copy(alpha = 0.5f),
                        shape = CircleShape,
                    )
                    .clickable { onSelect(color) },
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "已选择",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * 删除分类二次确认（BR-2.3）。
 * 分类下有任务时提示「该分类下的 N 个任务将移至「其他」」；无任务时普通确认。
 */
@Composable
private fun DeleteCategoryDialog(
    pending: CategoryCount,
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        containerColor = CardBg,
        title = {
            Text(
                text = "删除分类「${pending.name}」",
                color = TextMain,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pending.totalCount > 0) {
                    Text(
                        text = "该分类下的 ${pending.totalCount} 个任务将移至「${CategoryRules.FALLBACK_NAME}」",
                        color = TextMain,
                        fontSize = 14.sp,
                    )
                    Text(
                        text = "确认删除该分类吗？",
                        color = TextSub,
                        fontSize = 13.sp,
                    )
                } else {
                    Text(
                        text = "确定删除该分类吗？",
                        color = TextSub,
                        fontSize = 14.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !saving) {
                Text(
                    text = "删除",
                    color = if (saving) TextSub else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(text = "取消", color = TextSub)
            }
        },
    )
}
