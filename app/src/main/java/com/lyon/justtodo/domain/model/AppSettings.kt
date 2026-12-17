package com.lyon.justtodo.domain.model

/**
 * 主题模式（SR-1）：跟随系统 / 浅色 / 深色。
 *
 * @property storageValue 持久化到 setting 表的字符串值
 */
enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

/**
 * 用户可配置项（SR-1），对应 setting 表的三个业务键。
 *
 * @property defaultRemindOffsetMin 默认提醒提前量（分钟），SRS 默认 10 分钟
 * @property notificationEnabled 通知总开关；关闭后不排期也不发通知
 * @property themeMode 主题模式，默认跟随系统
 */
data class AppSettings(
    val defaultRemindOffsetMin: Int = DEFAULT_REMIND_OFFSET_MIN,
    val notificationEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
) {
    companion object {
        /** 默认提醒提前量（分钟），对应 SRS「默认提前 10 分钟」。 */
        const val DEFAULT_REMIND_OFFSET_MIN = 10

        /** 设置页可选的提前量档位（SR-1）。 */
        val REMIND_OFFSET_OPTIONS = listOf(0, 5, 10, 30)
    }
}
