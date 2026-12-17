package com.lyon.justtodo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = LightColors.indigo,
    onPrimary = Color.White,
    secondary = LightColors.violet,
    onSecondary = Color.White,
    tertiary = LightColors.pink,
    background = LightColors.bg,
    onBackground = LightColors.textMain,
    surface = LightColors.cardBg,
    onSurface = LightColors.textMain,
    surfaceVariant = LightColors.bg,
    onSurfaceVariant = LightColors.textSub,
    outline = LightColors.divider,
    error = LightColors.error,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkColors.indigo,
    onPrimary = Color(0xFF14142B),
    secondary = DarkColors.violet,
    onSecondary = Color(0xFF1C1333),
    tertiary = DarkColors.pink,
    background = DarkColors.bg,
    onBackground = DarkColors.textMain,
    surface = DarkColors.cardBg,
    onSurface = DarkColors.textMain,
    surfaceVariant = DarkColors.bg,
    onSurfaceVariant = DarkColors.textSub,
    outline = DarkColors.divider,
    error = DarkColors.error,
)

/**
 * 全局主题。
 *
 * 主题模式（跟随系统／浅色／深色）由设置页决定，[MainActivity] 计算出
 * [darkTheme] 后传入；不使用系统动态取色，保证浅深两套品牌色一致。
 */
@Composable
fun JustToDoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkColors else LightColors
    SideEffect {
        JustToDoPalette.current = palette
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
