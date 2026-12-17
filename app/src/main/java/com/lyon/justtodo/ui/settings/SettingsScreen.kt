package com.lyon.justtodo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub

/**
 * 设置页（P6）占位。
 *
 * 导航骨架（T01）先提供 Tab 入口；默认提前量、通知开关、主题、清空数据等
 * 在 T90 / T91 实现后替换这里。
 */
@Composable
fun SettingsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "设置",
            color = TextMain,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "提醒、主题与数据管理设置即将上线",
            color = TextSub,
            fontSize = 14.sp,
        )
    }
}
