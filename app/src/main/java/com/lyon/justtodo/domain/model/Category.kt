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
