package com.lyon.justtodo.data.local

import com.lyon.justtodo.data.local.dao.CategoryDao
import com.lyon.justtodo.data.local.entity.CategoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 分类表：名称唯一约束与可见性/排序。 */
class CategoryDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: CategoryDao

    @Before
    fun setUp() {
        db = createTestDatabase()
        dao = db.categoryDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insert_duplicateName_isIgnored() = runBlocking {
        assertTrue(dao.insert(category("工作")) > 0)

        val secondInsert = dao.insert(category("工作"))

        assertEquals(-1L, secondInsert)
        assertEquals(1, dao.count())
    }

    @Test
    fun observeVisible_hidesHiddenAndOrdersBySortOrder() = runBlocking {
        dao.insert(category("学习", sortOrder = 2))
        dao.insert(category("工作", sortOrder = 1))
        dao.insert(category("隐藏分类", sortOrder = 0, isHidden = 1))

        val names = dao.observeVisible().first().map { it.name }

        assertEquals(listOf("工作", "学习"), names)
    }

    @Test
    fun insertAll_ignoresDuplicatesInOneBatch() = runBlocking {
        dao.insertAll(listOf(category("A"), category("A"), category("B")))

        val names = dao.observeVisible().first().map { it.name }.toSet()

        assertEquals(setOf("A", "B"), names)
        assertEquals(2, dao.count())
    }

    private fun category(name: String, sortOrder: Int = 0, isHidden: Int = 0) = CategoryEntity(
        name = name,
        color = 0,
        sortOrder = sortOrder,
        isBuiltin = 0,
        isHidden = isHidden,
        createdAt = 0L,
    )
}
