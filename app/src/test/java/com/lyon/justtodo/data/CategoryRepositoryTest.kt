package com.lyon.justtodo.data

import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.domain.model.CategoryResult
import com.lyon.justtodo.domain.model.CategoryRules
import com.lyon.justtodo.domain.model.TaskDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * FR-2 任务分类的数据层契约测试（T23 / T20 / T21）：
 * - 分类任务计数与按分类过滤（AC-2.4）；
 * - 新增／改名／改色校验（AC-2.2 / AC-2.5 / BR-2.1 / BR-2.2）；
 * - 删除分类时的二次提示依据、事务内迁移与历史写入（AC-2.3 / BR-2.3）；
 * - 排序调整与隐藏分类只影响筛选条（BR-2.5）。
 */
class CategoryRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        db = createTestDatabase()
        repository = AppRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ---------- T23：计数与筛选 ----------

    @Test
    fun observeCategoriesWithCount_matchesBaselineData() = runBlocking {
        seedBaseline()

        val counts = repository.observeCategoriesWithCount().first()
        val byName = counts.associateBy { it.name }

        assertEquals(listOf("工作", "学习", "生活"), counts.map { it.name })
        // AC-2.4 基线角标：学习 4 未完成、工作 1、生活 1
        assertEquals(4, byName.getValue("学习").activeCount)
        assertEquals(1, byName.getValue("工作").activeCount)
        assertEquals(1, byName.getValue("生活").activeCount)
        // 总任务数（含已完成）：学习 5 / 工作 2 / 生活 3
        assertEquals(5, byName.getValue("学习").totalCount)
        assertEquals(2, byName.getValue("工作").totalCount)
        assertEquals(3, byName.getValue("生活").totalCount)
    }

    @Test
    fun observeCategoriesWithCount_baselineUnfinishedSumIsSix() = runBlocking {
        seedBaseline()

        val counts = repository.observeCategoriesWithCount().first()
        val studies = counts.first { it.name == "学习" }

        // 「全部」下未完成 6 条 = 学习 4 + 工作 1 + 生活 1
        assertEquals(6, counts.sumOf { it.activeCount })
        // 选「学习」共有 5 条（4 未完成 + 已完成 T-06）
        assertEquals(4, studies.activeCount)
        assertEquals(studies.totalCount, 5)
    }

    @Test
    fun observeTasksByCategory_returnsAllFiveStudyTasksIncludingCompleted() = runBlocking {
        seedBaseline()
        val studyId = studyId()

        val tasks = repository.observeTasksByCategory(studyId).first()

        assertEquals(5, tasks.size)
        assertTrue(tasks.all { it.categoryId == studyId })
        assertEquals(4, tasks.count { !it.isCompleted })
        assertEquals(1, tasks.count { it.isCompleted })
    }

    @Test
    fun observeCategoriesWithCount_excludesSoftDeletedTasksAndHiddenCategories() = runBlocking {
        repository.seedIfEmpty()
        val studyId = studyId()
        val taskId = repository.addTask(TaskDraft(title = "会被删除", categoryId = studyId))!!
        repository.deleteTask(taskId)

        val afterDelete = repository.observeCategoriesWithCount().first()
            .first { it.name == "学习" }
        assertEquals(0, afterDelete.activeCount)
        assertEquals(0, afterDelete.totalCount)

        db.categoryDao().updateHidden(studyId, 1)

        // 隐藏分类不出现在筛选条，但仍出现在管理页与任务标签映射中
        val visible = repository.observeCategoriesWithCount().first()
        assertFalse(visible.any { it.name == "学习" })
        val all = repository.observeAllCategoriesWithCount().first()
        assertEquals(listOf("工作", "学习", "生活"), all.map { it.name })
        assertTrue(repository.observeAllCategories().first().any { it.name == "学习" })
    }

    // ---------- T20：新增／改名／改色 ----------

    @Test
    fun addCategory_trimsNameAndAppendsAtEnd() = runBlocking {
        repository.seedIfEmpty()

        val result = repository.addCategory("  健身  ", CategoryRules.COLOR_PRESETS[1])

        assertEquals(CategoryResult.Success, result)
        val categories = repository.observeAllCategoriesWithCount().first()
        assertEquals(listOf("工作", "学习", "生活", "健身"), categories.map { it.name })
        val fitness = categories.last()
        assertFalse(fitness.isBuiltin)
        assertEquals(CategoryRules.COLOR_PRESETS[1], fitness.color)
        assertEquals(0, fitness.activeCount)
        assertEquals(0, fitness.totalCount)
    }

    @Test
    fun addCategory_rejectsInvalidNames() = runBlocking {
        repository.seedIfEmpty()

        assertEquals(
            CategoryResult.Error("请输入分类名称"),
            repository.addCategory("   ", CategoryRules.COLOR_PRESETS.first()),
        )
        assertEquals(
            CategoryResult.Error("分类名称不能超过 10 个字"),
            repository.addCategory("一二三四五六七八九十超", CategoryRules.COLOR_PRESETS.first()),
        )
        // 恰好 10 个字允许
        assertEquals(
            CategoryResult.Success,
            repository.addCategory("一二三四五六七八九十", CategoryRules.COLOR_PRESETS.first()),
        )
        assertEquals(
            CategoryResult.Error("「其他」为系统保留分类名"),
            repository.addCategory("其他", CategoryRules.COLOR_PRESETS.first()),
        )
        assertEquals(4, db.categoryDao().count())
    }

    @Test
    fun addCategory_rejectsDuplicateNameForAc25() = runBlocking {
        repository.seedIfEmpty()

        val result = repository.addCategory("学习", CategoryRules.COLOR_PRESETS.first())

        assertEquals(CategoryResult.Error("已存在同名分类"), result)
        assertEquals(3, db.categoryDao().count())
    }

    @Test
    fun updateCategory_renamesAndRecolorsCustomCategory() = runBlocking {
        repository.seedIfEmpty()
        repository.addCategory("健身", CategoryRules.COLOR_PRESETS.first())
        val fitness = db.categoryDao().getByName("健身")!!

        val result = repository.updateCategory(fitness.id, "  运动  ", CategoryRules.COLOR_PRESETS[2])

        assertEquals(CategoryResult.Success, result)
        val updated = db.categoryDao().getById(fitness.id)!!
        assertEquals("运动", updated.name)
        assertEquals(CategoryRules.COLOR_PRESETS[2], updated.color)
        assertEquals(0, updated.isBuiltin)
    }

    @Test
    fun updateCategory_rejectsDuplicateCustomRename() = runBlocking {
        repository.seedIfEmpty()
        repository.addCategory("健身", CategoryRules.COLOR_PRESETS.first())
        val fitness = db.categoryDao().getByName("健身")!!

        val result = repository.updateCategory(fitness.id, "工作", CategoryRules.COLOR_PRESETS.first())

        assertEquals(CategoryResult.Error("已存在同名分类"), result)
        assertEquals("健身", db.categoryDao().getById(fitness.id)!!.name)
    }

    @Test
    fun updateCategory_builtinCanRecolorButNotRename() = runBlocking {
        repository.seedIfEmpty()
        val work = db.categoryDao().getByName("工作")!!

        assertEquals(
            CategoryResult.Error("内置分类不能改名"),
            repository.updateCategory(work.id, "上班", work.color),
        )
        assertEquals(
            CategoryResult.Success,
            repository.updateCategory(work.id, work.name, CategoryRules.COLOR_PRESETS[5]),
        )

        val updated = db.categoryDao().getById(work.id)!!
        assertEquals("工作", updated.name)
        assertEquals(CategoryRules.COLOR_PRESETS[5], updated.color)
        assertEquals(1, updated.isBuiltin)
    }

    @Test
    fun updateCategory_missingCategoryReturnsError() = runBlocking {
        assertEquals(
            CategoryResult.Error("分类不存在"),
            repository.updateCategory(999L, "任意", CategoryRules.COLOR_PRESETS.first()),
        )
    }

    // ---------- T21：删除与迁移 ----------

    @Test
    fun deleteCategory_builtinIsRejected() = runBlocking {
        seedBaseline()

        val result = repository.deleteCategory(studyId())

        assertEquals(CategoryResult.Error("内置分类不能删除"), result)
        assertEquals(3, db.categoryDao().count())
    }

    @Test
    fun deleteCategory_migratesTasksToFallbackAndWritesHistoryInOneGo() = runBlocking {
        seedBaseline()
        assertEquals(CategoryResult.Success, repository.addCategory("健身", CategoryRules.COLOR_PRESETS[1]))
        val fitnessId = db.categoryDao().getByName("健身")!!.id
        val taskIds = (1..3).map { index ->
            repository.addTask(TaskDraft(title = "健身任务 $index", categoryId = fitnessId))!!
        }
        val fitnessCount = repository.observeAllCategoriesWithCount().first()
            .first { it.id == fitnessId }
        // 删除前提示依据：该分类下 3 个任务
        assertEquals(3, fitnessCount.totalCount)
        assertEquals(3, fitnessCount.activeCount)

        val result = repository.deleteCategory(fitnessId)

        assertEquals(CategoryResult.Success, result)
        // 分类已删除，兜底分类「其他」自动出现且不可删除（AC-2.3）
        assertNull(db.categoryDao().getById(fitnessId))
        val fallback = db.categoryDao().getByName(CategoryRules.FALLBACK_NAME)
        assertNotNull(fallback)
        assertEquals(1, fallback!!.isBuiltin)
        assertEquals(
            CategoryResult.Error("「其他」分类不能删除"),
            repository.deleteCategory(fallback.id),
        )

        // 3 个任务仍然存在，并全部归属「其他」
        val tasks = repository.observeTasks().first()
        assertEquals(3, tasks.count { it.categoryId == fallback.id })
        taskIds.forEach { id ->
            assertNotNull(repository.getTask(id))
            // 迁移过程写入任务历史
            val history = db.taskHistoryDao().observeForTask(id).first()
            assertTrue(
                history.any { it.changeType == "edit" && it.toValue == "categoryId=${fallback.id}" }
            )
        }

        // 计数正确：其他 3/3，原健身分类消失
        val counts = repository.observeAllCategoriesWithCount().first()
        assertFalse(counts.any { it.name == "健身" })
        val fallbackCount = counts.first { it.name == CategoryRules.FALLBACK_NAME }
        assertEquals(3, fallbackCount.activeCount)
        assertEquals(3, fallbackCount.totalCount)
    }

    @Test
    fun deleteCategory_migratesSoftDeletedTasksTooSoForeignKeyHolds() = runBlocking {
        repository.seedIfEmpty()
        repository.addCategory("健身", CategoryRules.COLOR_PRESETS[1])
        val fitnessId = db.categoryDao().getByName("健身")!!.id
        val deletedId = repository.addTask(TaskDraft(title = "已删除", categoryId = fitnessId))!!
        val visibleId = repository.addTask(TaskDraft(title = "可见", categoryId = fitnessId))!!
        repository.deleteTask(deletedId)

        val result = repository.deleteCategory(fitnessId)

        assertEquals(CategoryResult.Success, result)
        val fallback = db.categoryDao().getByName(CategoryRules.FALLBACK_NAME)!!
        assertEquals(fallback.id, repository.getTask(visibleId)!!.categoryId)
        // 软删除的任务也被迁走（只是首页不可见）
        val rawDeleted = db.taskDao().getById(deletedId)
        assertEquals(fallback.id, rawDeleted?.categoryId)
    }

    @Test
    fun deleteCategory_lastRemainingCategoryIsRejected() = runBlocking {
        // 空库里只有一个自定义分类：禁止删除最后一个分类
        val id = db.categoryDao().insert(
            CategoryEntity(
                name = "唯一",
                color = CategoryRules.COLOR_PRESETS.first(),
                sortOrder = 0,
                isBuiltin = 0,
                createdAt = 0L,
            )
        )

        val result = repository.deleteCategory(id)

        assertEquals(CategoryResult.Error("至少保留一个分类"), result)
        assertNotNull(db.categoryDao().getById(id))
    }

    @Test
    fun deleteCategory_missingCategoryReturnsError() = runBlocking {
        assertEquals(
            CategoryResult.Error("分类不存在"),
            repository.deleteCategory(999L),
        )
    }

    @Test
    fun deleteCategory_withZeroTasksStillSucceeds() = runBlocking {
        repository.seedIfEmpty()
        repository.addCategory("空分类", CategoryRules.COLOR_PRESETS[3])
        val id = db.categoryDao().getByName("空分类")!!.id

        assertEquals(CategoryResult.Success, repository.deleteCategory(id))
        assertNull(db.categoryDao().getById(id))
    }

    // ---------- 排序 ----------

    @Test
    fun moveCategory_reordersSortOrderSequentially() = runBlocking {
        repository.seedIfEmpty()
        val lifeId = db.categoryDao().getByName("生活")!!.id

        assertTrue(repository.moveCategory(lifeId, moveUp = true))

        val afterUp = db.categoryDao().getAll()
        assertEquals(listOf("工作", "生活", "学习"), afterUp.map { it.name })
        assertEquals(listOf(0, 1, 2), afterUp.map { it.sortOrder })
        // 筛选条与管理页都按新顺序返回
        assertEquals(
            listOf("工作", "生活", "学习"),
            repository.observeCategoriesWithCount().first().map { it.name },
        )

        // 已在顶部继续上移无效
        val workId = db.categoryDao().getByName("工作")!!.id
        assertFalse(repository.moveCategory(workId, moveUp = true))
        // 已在底部继续下移无效
        val studyId = studyId()
        assertFalse(repository.moveCategory(studyId, moveUp = false))
        // 不存在的分类
        assertFalse(repository.moveCategory(999L, moveUp = true))
    }

    // ---------- 辅助 ----------

    private suspend fun studyId(): Long = db.categoryDao().getByName("学习")!!.id

    /**
     * 写入验收基线（6.5）：
     * 学习 T-01/T-02/T-08/T-09 未完成 + T-06 已完成；
     * 工作 T-03 未完成 + T-10 已完成；
     * 生活 T-04 未完成 + T-05/T-07 已完成。
     */
    private suspend fun seedBaseline() {
        repository.seedIfEmpty()
        val work = db.categoryDao().getByName("工作")!!.id
        val study = db.categoryDao().getByName("学习")!!.id
        val life = db.categoryDao().getByName("生活")!!.id

        listOf("T-01", "T-02", "T-08", "T-09").forEach { title ->
            repository.addTask(TaskDraft(title = title, categoryId = study))
        }
        repository.toggleTask(repository.addTask(TaskDraft(title = "T-06", categoryId = study))!!)

        repository.addTask(TaskDraft(title = "T-03", categoryId = work))
        repository.toggleTask(repository.addTask(TaskDraft(title = "T-10", categoryId = work))!!)

        repository.addTask(TaskDraft(title = "T-04", categoryId = life))
        listOf("T-05", "T-07").forEach { title ->
            repository.toggleTask(repository.addTask(TaskDraft(title = title, categoryId = life))!!)
        }
    }
}
