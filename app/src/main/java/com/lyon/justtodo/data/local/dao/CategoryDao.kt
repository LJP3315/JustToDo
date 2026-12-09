package com.lyon.justtodo.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.lyon.justtodo.data.local.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * 分类表访问入口（表 6-1）。
 *
 * 目前首页只用于取默认分类与将来的分类筛选条；
 * 分类增删改会与任务迁移一起放在同一事务中（后续实现分类管理时补充）。
 */
@Dao
interface CategoryDao {

    /** 观察筛选条中可见的分类，按 sort_order 升序。 */
    @Query("SELECT * FROM category WHERE is_hidden = 0 ORDER BY sort_order ASC, id ASC")
    fun observeVisible(): Flow<List<CategoryEntity>>

    /** 一次性读取全部分类，用于确定默认分类。 */
    @Query("SELECT * FROM category ORDER BY sort_order ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    /** 分类条数，用于判断是否需要写入种子数据。 */
    @Query("SELECT COUNT(*) FROM category")
    suspend fun count(): Int

    /** 批量插入种子分类；name 唯一冲突时忽略，保证幂等。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    /** 插入单个分类，返回自增主键。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity): Long
}
