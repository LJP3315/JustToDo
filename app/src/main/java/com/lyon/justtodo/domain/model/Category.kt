package com.lyon.justtodo.domain.model

/**
 * 领域层的分类模型，对应需求文档表 6-1。
 *
 * @property id 分类主键
 * @property name 分类名（1～10 字）
 * @property color ARGB 颜色值
 * @property sortOrder 排序号，越小越靠前
 * @property isBuiltin 是否为内置分类（工作／学习／生活），内置分类不可删除
 */
data class Category(
    val id: Long,
    val name: String,
    val color: Int,
    val sortOrder: Int = 0,
    val isBuiltin: Boolean = false,
)

/**
 * 分类 + 任务计数，供首页筛选条角标与分类管理页使用。
 *
 * @property category 分类本身
 * @property activeCount 未完成任务数（status != 2 且未删除），对应 BR-2.4 角标
 * @property totalCount 未删除任务总数（含已完成），用于删除确认文案
 */
data class CategoryCount(
    val category: Category,
    val activeCount: Int,
    val totalCount: Int = activeCount,
) {
    val id: Long get() = category.id
    val name: String get() = category.name
    val color: Int get() = category.color
    val isBuiltin: Boolean get() = category.isBuiltin
}

/**
 * 分类写操作的结果。
 *
 * 名称校验失败、重名、内置分类不可删除等情况不抛异常，
 * 通过 [Error.message] 交给界面提示（AC-2.5）。
 */
sealed interface CategoryResult {
    data object Success : CategoryResult
    data class Error(val message: String) : CategoryResult
}

/**
 * 分类相关的固定规则与预设（BR-2.1 / BR-2.2 / BR-2.3）。
 */
object CategoryRules {
    /** 分类名长度上限（去空白后 1～10 字）。 */
    const val MAX_NAME_LENGTH = 10

    /** 删除分类后任务迁入的兜底分类名；该分类不可删除。 */
    const val FALLBACK_NAME = "其他"

    /** 兜底分类的颜色。 */
    const val FALLBACK_COLOR = 0xFF94A3B8.toInt()

    /** 内置种子分类（BR-2.1）。 */
    const val BUILTIN_WORK = "工作"
    const val BUILTIN_STUDY = "学习"
    const val BUILTIN_LIFE = "生活"

    /**
     * 自定义分类可选的颜色，共 8 种（BR-2.2）。
     * 取值与内置分类、主题色保持同一色系。
     */
    val COLOR_PRESETS: List<Int> = listOf(
        0xFF5B5BD6.toInt(), // 靛蓝
        0xFF22C55E.toInt(), // 绿
        0xFFF59E0B.toInt(), // 橙
        0xFFFF8FB1.toInt(), // 粉
        0xFF8E6CF0.toInt(), // 紫
        0xFF06B6D4.toInt(), // 青
        0xFFEF4444.toInt(), // 红
        0xFF14B8A6.toInt(), // 蓝绿
    )
}
