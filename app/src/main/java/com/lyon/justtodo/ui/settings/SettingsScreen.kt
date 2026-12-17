package com.lyon.justtodo.ui.settings

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyon.justtodo.domain.model.AppSettings
import com.lyon.justtodo.domain.model.ThemeMode
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.DividerColor
import com.lyon.justtodo.ui.theme.ErrorRed
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub

/**
 * 设置页（P6 / SR-1 / SR-3）。
 *
 * 包含：
 * - 提醒：默认提醒提前量（0／5／10／30 分钟）与到期通知总开关；
 * - 主题：跟随系统／浅色／深色；
 * - 分类管理、关于入口；
 * - 数据管理：清空所有数据（连续两次确认）；
 * - Debug 构建下的基线数据一键注入入口。
 *
 * @param onOpenCategoryManagement 点击「分类管理」入口的回调
 * @param onOpenAbout 点击「关于」入口的回调
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenCategoryManagement: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showClearStep1 by remember { mutableStateOf(false) }
    var showClearStep2 by remember { mutableStateOf(false) }
    var showInjectConfirm by remember { mutableStateOf(false) }
    // 基线数据入口只在 Debug 构建显示，避免正式包出现破坏性调试按钮。
    val isDebuggable = remember {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    LaunchedEffect(state.message) {
        val text = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.clearMessage()
    }

    Scaffold(
        modifier = modifier,
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "设置",
                color = TextMain,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "提醒、主题与数据管理",
                color = TextSub,
                fontSize = 14.sp,
            )

            ReminderSettingsCard(
                settings = state.settings,
                enabled = !state.busy,
                onOffsetChange = viewModel::setDefaultRemindOffsetMin,
                onNotificationChange = viewModel::setNotificationEnabled,
            )

            ThemeSettingsCard(
                selected = state.settings.themeMode,
                enabled = !state.busy,
                onThemeChange = viewModel::setTheme,
            )

            EntryCard(
                title = "分类管理",
                subtitle = "新增、改名、改色、排序与删除分类",
                onClick = onOpenCategoryManagement,
            )

            EntryCard(
                title = "关于 JustToDo",
                subtitle = "版本号、开源许可与 AI 使用说明",
                onClick = onOpenAbout,
            )

            DataManagementCard(
                enabled = !state.busy,
                onClearAll = { showClearStep1 = true },
            )

            if (isDebuggable) {
                DebugBaselineCard(
                    enabled = !state.busy,
                    onInject = { showInjectConfirm = true },
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    // 清空数据二次确认的第一步：说明影响范围。
    if (showClearStep1) {
        AlertDialog(
            onDismissRequest = { showClearStep1 = false },
            containerColor = CardBg,
            title = { Text(text = "清空所有数据？", color = TextMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "将删除全部任务、历史记录、自定义分类与设置，并恢复内置分类和默认设置。" +
                        "此操作不可撤销。",
                    color = TextSub,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearStep1 = false
                        showClearStep2 = true
                    }
                ) {
                    Text(text = "继续", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearStep1 = false }) {
                    Text(text = "取消", color = TextSub)
                }
            },
        )
    }

    // 第二步：明确提示数据无法恢复，确认后才真正清空。
    if (showClearStep2) {
        AlertDialog(
            onDismissRequest = { showClearStep2 = false },
            containerColor = CardBg,
            title = { Text(text = "再次确认清空？", color = TextMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "所有任务、历史与设置将被永久删除，无法恢复。确定继续吗？",
                    color = TextSub,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearStep2 = false
                        viewModel.clearAllData()
                    }
                ) {
                    Text(text = "确认清空", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearStep2 = false }) {
                    Text(text = "取消", color = TextSub)
                }
            },
        )
    }

    if (showInjectConfirm) {
        AlertDialog(
            onDismissRequest = { showInjectConfirm = false },
            containerColor = CardBg,
            title = { Text(text = "注入基线数据", color = TextMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "将清空当前任务与自定义分类，并写入 SRS 6.5 的 10 条基线任务" +
                        "（基准日 2026-12-09）。是否继续？",
                    color = TextSub,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showInjectConfirm = false
                        viewModel.injectBaselineData()
                    }
                ) {
                    Text(text = "注入", color = Indigo, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showInjectConfirm = false }) {
                    Text(text = "取消", color = TextSub)
                }
            },
        )
    }
}

/** 提醒设置卡片：默认提前量与通知总开关。 */
@Composable
private fun ReminderSettingsCard(
    settings: AppSettings,
    enabled: Boolean,
    onOffsetChange: (Int) -> Unit,
    onNotificationChange: (Boolean) -> Unit,
) {
    SettingsCard(title = "提醒") {
        Text(
            text = "默认提醒提前量",
            color = TextMain,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "新建任务默认使用该提前量，修改后立即生效",
            color = TextSub,
            fontSize = 12.sp,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppSettings.REMIND_OFFSET_OPTIONS.forEach { minutes ->
                FilterChip(
                    selected = settings.defaultRemindOffsetMin == minutes,
                    onClick = { onOffsetChange(minutes) },
                    enabled = enabled,
                    label = { Text(offsetOptionLabel(minutes)) },
                )
            }
        }
        HorizontalDivider(color = DividerColor)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "到期通知",
                    color = TextMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "关闭后取消所有提醒且不再弹通知；重新开启会恢复未完成任务的提醒",
                    color = TextSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            Switch(
                checked = settings.notificationEnabled,
                onCheckedChange = onNotificationChange,
                enabled = enabled,
            )
        }
    }
}

/** 主题设置卡片：跟随系统／浅色／深色。 */
@Composable
private fun ThemeSettingsCard(
    selected: ThemeMode,
    enabled: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
) {
    SettingsCard(title = "主题") {
        Text(
            text = "选择界面配色，立即生效",
            color = TextSub,
            fontSize = 12.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = selected == mode,
                    onClick = { onThemeChange(mode) },
                    enabled = enabled,
                    label = { Text(themeLabel(mode)) },
                )
            }
        }
    }
}

/** 数据管理卡片：清空所有数据。 */
@Composable
private fun DataManagementCard(
    enabled: Boolean,
    onClearAll: () -> Unit,
) {
    SettingsCard(title = "数据管理") {
        Text(
            text = "清空所有任务、历史记录与设置，取消全部提醒，并恢复内置分类和默认设置。",
            color = TextSub,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
        OutlinedButton(
            onClick = onClearAll,
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)),
        ) {
            Text(text = "清空所有数据", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 仅 Debug 构建显示的基线数据注入卡片（T03）。 */
@Composable
private fun DebugBaselineCard(
    enabled: Boolean,
    onInject: () -> Unit,
) {
    SettingsCard(title = "调试（仅 Debug 构建）") {
        Text(
            text = "一键注入 SRS 表 6-7 的 10 条基线任务（基准日 2026-12-09），" +
                "会先清空当前任务与自定义分类，便于核对表 6-8 统计口径。",
            color = TextSub,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
        Button(
            onClick = onInject,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = Indigo),
        ) {
            Text(text = "注入基线数据", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 可点击的设置入口卡片（分类管理、关于）。 */
@Composable
private fun EntryCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    color = TextMain,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    color = TextSub,
                    fontSize = 12.sp,
                )
            }
            Text(
                text = "›",
                color = TextSub,
                fontSize = 22.sp,
            )
        }
    }
}

/** 统一的圆角白底卡片容器。 */
@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                color = TextMain,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

private fun offsetOptionLabel(minutes: Int): String =
    if (minutes == 0) "到期时" else "提前 $minutes 分钟"

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
}
