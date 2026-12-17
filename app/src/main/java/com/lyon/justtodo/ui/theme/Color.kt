package com.lyon.justtodo.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

/** 一套语义色板：浅色与深色各一份，界面只引用下面的顶层 token。 */
data class JustToDoColors(
    val indigo: Color,
    val violet: Color,
    val pink: Color,
    val bg: Color,
    val cardBg: Color,
    val textMain: Color,
    val textSub: Color,
    val divider: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
)

val LightColors = JustToDoColors(
    indigo = Color(0xFF5B5BD6),
    violet = Color(0xFF8E6CF0),
    pink = Color(0xFFFF8FB1),
    bg = Color(0xFFF6F5FB),
    cardBg = Color.White,
    textMain = Color(0xFF23223A),
    textSub = Color(0xFF8A89A6),
    divider = Color(0xFFE4E3F0),
    success = Color(0xFF2E7D32),
    warning = Color(0xFFF57C00),
    error = Color(0xFFD32F2F),
)

val DarkColors = JustToDoColors(
    indigo = Color(0xFF9E9EFF),
    violet = Color(0xFFB8A3FF),
    pink = Color(0xFFF4A6BC),
    bg = Color(0xFF121218),
    cardBg = Color(0xFF1E1E28),
    textMain = Color(0xFFECEBF5),
    textSub = Color(0xFF9C9BB5),
    divider = Color(0xFF343445),
    success = Color(0xFF81C784),
    warning = Color(0xFFFFB74D),
    error = Color(0xFFEFA6A6),
)

/**
 * 当前生效的色板。
 *
 * 由 [JustToDoTheme] 根据主题模式切换；token 用 getter 读取 snapshot state，
 * 主题改变时所有使用 token 的 Composable 会自动重组换色。
 */
object JustToDoPalette {
    var current: JustToDoColors by mutableStateOf(LightColors)
        internal set
}

val Indigo: Color get() = JustToDoPalette.current.indigo
val Violet: Color get() = JustToDoPalette.current.violet
val Pink: Color get() = JustToDoPalette.current.pink
val Bg: Color get() = JustToDoPalette.current.bg
val CardBg: Color get() = JustToDoPalette.current.cardBg
val TextMain: Color get() = JustToDoPalette.current.textMain
val TextSub: Color get() = JustToDoPalette.current.textSub
val DividerColor: Color get() = JustToDoPalette.current.divider
val SuccessGreen: Color get() = JustToDoPalette.current.success
val WarningOrange: Color get() = JustToDoPalette.current.warning
val ErrorRed: Color get() = JustToDoPalette.current.error
