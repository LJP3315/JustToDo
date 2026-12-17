package com.lyon.justtodo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyon.justtodo.ui.theme.Bg
import com.lyon.justtodo.ui.theme.CardBg
import com.lyon.justtodo.ui.theme.TextMain
import com.lyon.justtodo.ui.theme.TextSub

/**
 * 设置页（P6）占位。
 *
 * 导航骨架（T01）先提供 Tab 入口；分类管理入口（FR-2）已可用，
 * 默认提前量、通知开关、主题、清空数据等在 T90 / T91 实现后替换这里。
 *
 * @param onOpenCategoryManagement 点击「分类管理」入口的回调
 */
@Composable
fun SettingsScreen(
    onOpenCategoryManagement: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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

        Surface(
            onClick = onOpenCategoryManagement,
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
                        text = "分类管理",
                        color = TextMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "新增、改名、改色、排序与删除分类",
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
}
