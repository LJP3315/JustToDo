package com.lyon.justtodo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.Indigo
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub

/**
 * 关于页（SR-5）。
 *
 * 展示应用版本号、开源许可清单，并提供 AI 使用说明入口（NFR-S3）。
 * 版本号通过 PackageManager 读取，避免构建变体之间手工维护不一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }
    var showAiStatement by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "关于",
                        color = TextMain,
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AboutCard(title = "应用信息") {
                AboutRow(label = "名称", value = "JustToDo")
                AboutRow(label = "版本", value = versionName)
                Text(
                    text = "个人任务管理与提醒系统：支持任务分类、到期提醒、进度跟踪与统计。",
                    color = TextSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }

            AboutCard(title = "开源许可") {
                Text(
                    text = "JustToDo 使用了以下开源组件，感谢它们的作者与社区：",
                    color = TextSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                LicenseRow(name = "Kotlin / Kotlin Coroutines", license = "Apache License 2.0")
                LicenseRow(name = "Jetpack Compose / Material 3", license = "Apache License 2.0")
                LicenseRow(name = "Navigation Compose / Lifecycle", license = "Apache License 2.0")
                LicenseRow(name = "Room Persistence Library", license = "Apache License 2.0")
                LicenseRow(name = "JUnit 4（测试）", license = "Eclipse Public License 1.0")
            }

            Surface(
                onClick = { showAiStatement = true },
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
                            text = "AI 使用说明",
                            color = TextMain,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "查看 AI 编程助手在本项目中的使用方式与边界",
                            color = TextSub,
                            fontSize = 12.sp,
                        )
                    }
                    Text(text = "›", color = TextSub, fontSize = 22.sp)
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (showAiStatement) {
        AlertDialog(
            onDismissRequest = { showAiStatement = false },
            containerColor = CardBg,
            title = {
                Text(
                    text = "AI 使用说明",
                    color = TextMain,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "开发过程：本项目在需求分析、架构设计、编码、测试与文档编写中，使用了 AI 编程助手（Claude Code）辅助生成与审查代码。所有 AI 产出的代码均已由开发者人工审阅、修改并通过单元测试验证，由开发者对最终实现负责。",
                        color = TextSub,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Text(
                        text = "运行时：应用本身不调用任何 AI 服务，不会将任务、分类、设置等用户数据上传或共享给第三方；全部数据仅保存在本机数据库内。",
                        color = TextSub,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAiStatement = false }) {
                    Text(text = "知道了", color = Indigo, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun AboutCard(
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

@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = TextSub, fontSize = 13.sp)
        Text(
            text = value,
            color = TextMain,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LicenseRow(name: String, license: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = name, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(text = license, color = TextSub, fontSize = 12.sp)
    }
}
