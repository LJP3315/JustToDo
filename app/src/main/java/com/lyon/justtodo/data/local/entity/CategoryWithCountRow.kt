package com.lyon.justtodo.data.local.entity

import androidx.room3.ColumnInfo
import androidx.room3.Embedded

/**
 * 分类及任务计数的查询结果行（非实体表）。
 *
 * 由 [com.lyon.justtodo.data.local.dao.CategoryDao] 的子查询计算：
 * - [activeCount]：该分类下未完成且未删除的任务数（首页角标，BR-2.4）；
 * - [totalCount]：该分类下未删除的任务总数（分类管理页与删除确认文案）。
 */
data class CategoryWithCountRow(
    @Embedded val category: CategoryEntity,
    @ColumnInfo(name = "active_count") val activeCount: Int,
    @ColumnInfo(name = "total_count") val totalCount: Int,
)
