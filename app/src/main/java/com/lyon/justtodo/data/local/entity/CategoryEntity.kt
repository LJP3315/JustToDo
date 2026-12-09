package com.lyon.justtodo.data.local.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * 分类实体，对应需求文档表 6-1 `category`。
 *
 * 内置分类（工作／学习／生活）的 [isBuiltin] = 1，不允许删除；
 * [isHidden] = 1 表示在筛选条中隐藏。
 */
@Entity(
    tableName = "category",
    indices = [Index(value = ["name"], unique = true, name = "index_category_name")],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    /** 分类名，1～10 字，全表唯一。 */
    @ColumnInfo(name = "name")
    val name: String,

    /** ARGB 颜色值，例如 0xFF5B5BD6。 */
    @ColumnInfo(name = "color")
    val color: Int,

    /** 排序号，越小越靠前。 */
    @ColumnInfo(name = "sort_order", defaultValue = "0")
    val sortOrder: Int = 0,

    /** 1 表示内置分类，不可删除。 */
    @ColumnInfo(name = "is_builtin", defaultValue = "0")
    val isBuiltin: Int = 0,

    /** 1 表示在筛选条中隐藏。 */
    @ColumnInfo(name = "is_hidden", defaultValue = "0")
    val isHidden: Int = 0,

    /** 创建时间（毫秒时间戳）。 */
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
