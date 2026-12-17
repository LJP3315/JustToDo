package com.lyon.justtodo.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.data.local.entity.CategoryWithCountRow
import com.lyon.justtodo.data.local.entity.TaskHistoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * 分类表访问入口（表 6-1）。
 *
 * 分类删除与任务迁移、迁移历史写入放在同一个 @Transaction 方法里（BR-2.3），
 * 保证任何一步失败都整体回滚，不会出现「分类没了但任务指向不存在的分类」。
 */
@Dao
interface CategoryDao {

    /** 观察筛选条中可见的分类，按 sort_order 升序。 */
    @Query("SELECT * FROM category WHERE is_hidden = 0 ORDER BY sort_order ASC, id ASC")
    fun observeVisible(): Flow<List<CategoryEntity>>

    /** 观察全部分类（含隐藏），供任务卡片标签映射与编辑页使用。 */
    @Query("SELECT * FROM category ORDER BY sort_order ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    /** 观察筛选条可见分类及其任务计数（首页角标，BR-2.4）。 */
    @Query(
        "$CATEGORY_COUNT_SELECT WHERE c.is_hidden = 0 ORDER BY c.sort_order ASC, c.id ASC"
    )
    fun observeVisibleWithCount(): Flow<List<CategoryWithCountRow>>

    /** 观察全部分类及其任务计数（分类管理页 P4）。 */
    @Query("$CATEGORY_COUNT_SELECT ORDER BY c.sort_order ASC, c.id ASC")
    fun observeAllWithCount(): Flow<List<CategoryWithCountRow>>

    /** 一次性读取全部分类，用于确定默认分类。 */
    @Query("SELECT * FROM category ORDER BY sort_order ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    /** 按主键查分类。 */
    @Query("SELECT * FROM category WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    /** 按名称查分类，用于重名校验与兜底分类查找。 */
    @Query("SELECT * FROM category WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): CategoryEntity?

    /** 分类条数，用于判断是否需要写入种子数据。 */
    @Query("SELECT COUNT(*) FROM category")
    suspend fun count(): Int

    /** 当前最大排序号；表为空时返回 -1，新分类排在最后。 */
    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM category")
    suspend fun maxSortOrder(): Int

    /** 批量插入种子分类；name 唯一冲突时忽略，保证幂等。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    /** 插入单个分类，返回自增主键；重名时返回 -1。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity): Long

    /** 更新分类名称与颜色。 */
    @Query("UPDATE category SET name = :name, color = :color WHERE id = :id")
    suspend fun updateNameAndColor(id: Long, name: String, color: Int)

    /** 只更新颜色（内置分类不允许改名时使用）。 */
    @Query("UPDATE category SET color = :color WHERE id = :id")
    suspend fun updateColor(id: Long, color: Int)

    /** 更新排序号。 */
    @Query("UPDATE category SET sort_order = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    /** 把分类标记为内置（兜底分类「其他」首次创建或提升时使用）。 */
    @Query("UPDATE category SET is_builtin = 1 WHERE id = :id")
    suspend fun markBuiltin(id: Long)

    /** 隐藏／显示分类；只影响筛选条展示（BR-2.5）。 */
    @Query("UPDATE category SET is_hidden = :hidden WHERE id = :id")
    suspend fun updateHidden(id: Long, hidden: Int)

    /** 按主键删除分类。调用方需先完成迁移并校验。 */
    @Query("DELETE FROM category WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** 清空全部分类（清空数据 / 注入基线数据时使用，调用方需先清空任务）。 */
    @Query("DELETE FROM category")
    suspend fun deleteAll()

    /** 查询分类下未删除任务的 id，用于写迁移历史。 */
    @Query("SELECT id FROM task WHERE category_id = :categoryId AND is_deleted = 0")
    suspend fun getVisibleTaskIdsInCategory(categoryId: Long): List<Long>

    /**
     * 把 [fromCategoryId] 下的全部任务（含已软删除，避免外键约束阻止删除分类）
     * 迁到 [toCategoryId]，并让版本号 +1。
     *
     * @return 受影响的任务行数
     */
    @Query(
        "UPDATE task SET category_id = :toCategoryId, updated_at = :now, " +
            "version = version + 1 WHERE category_id = :fromCategoryId"
    )
    suspend fun moveTasksToCategory(fromCategoryId: Long, toCategoryId: Long, now: Long): Int

    /** 写入一条任务历史（分类迁移时复用任务历史表）。 */
    @Insert
    suspend fun insertHistory(history: TaskHistoryEntity)

    /**
     * 上移／下移分类，并在同一事务里重排 sort_order。
     *
     * @return true 表示位置发生变化；已在顶部/底部或分类不存在时返回 false
     */
    @Transaction
    suspend fun moveCategory(id: Long, moveUp: Boolean): Boolean {
        val ordered = getAll().toMutableList()
        val index = ordered.indexOfFirst { it.id == id }
        if (index < 0) return false
        val target = if (moveUp) index - 1 else index + 1
        if (target !in ordered.indices) return false
        val moved = ordered.removeAt(index)
        ordered.add(target, moved)
        ordered.forEachIndexed { newOrder, category ->
            if (category.sortOrder != newOrder) updateSortOrder(category.id, newOrder)
        }
        return true
    }

    /**
     * 在一个事务内完成「删除分类 + 任务迁移到兜底分类 + 写迁移历史」。
     *
     * 兜底分类「其他」不存在时自动创建并标记为内置（不可删除）；
     * 已存在但非内置时同样提升为内置。
     *
     * @return 迁移的任务行数；分类不存在、是内置分类、是最后一个分类，
     *   或待删分类本身就是兜底分类时返回 null
     */
    @Transaction
    suspend fun deleteCategoryWithMigration(
        categoryId: Long,
        fallbackName: String,
        fallbackColor: Int,
        now: Long,
    ): Int? {
        val category = getById(categoryId) ?: return null
        if (category.isBuiltin == 1) return null
        if (category.name == fallbackName) return null
        if (count() <= 1) return null

        val fallback = getByName(fallbackName) ?: run {
            val newId = insert(
                CategoryEntity(
                    name = fallbackName,
                    color = fallbackColor,
                    sortOrder = maxSortOrder() + 1,
                    isBuiltin = 1,
                    createdAt = now,
                )
            )
            getById(newId) ?: return null
        }
        if (fallback.id == categoryId) return null
        if (fallback.isBuiltin == 0) markBuiltin(fallback.id)

        val visibleTaskIds = getVisibleTaskIdsInCategory(categoryId)
        val moved = moveTasksToCategory(categoryId, fallback.id, now)
        visibleTaskIds.forEach { taskId ->
            insertHistory(
                TaskHistoryEntity(
                    taskId = taskId,
                    changeType = "edit",
                    fromValue = "categoryId=$categoryId",
                    toValue = "categoryId=${fallback.id}",
                    changedAt = now,
                    remark = "分类「${category.name}」删除，任务迁移至「${fallback.name}」",
                )
            )
        }
        deleteById(categoryId)
        return moved
    }
}

/** 分类 + 未完成/总任务数子查询，复用在外层可见与全部两种查询里。 */
private const val CATEGORY_COUNT_SELECT = """
    SELECT c.id, c.name, c.color, c.sort_order, c.is_builtin, c.is_hidden, c.created_at,
           (SELECT COUNT(*) FROM task t
            WHERE t.category_id = c.id AND t.is_deleted = 0 AND t.status <> 2) AS active_count,
           (SELECT COUNT(*) FROM task t
            WHERE t.category_id = c.id AND t.is_deleted = 0) AS total_count
    FROM category c
"""
