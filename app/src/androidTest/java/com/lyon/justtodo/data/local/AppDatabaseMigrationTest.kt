package com.lyon.justtodo.data.local

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 数据库迁移测试（真机/模拟器）。
 *
 * 当前 schema 只有 v1，所以先建立「v1 基线」：
 * 1. 用 [MigrationTestHelper] 按 `app/schemas/.../1.json` 建一个 v1 库；
 * 2. 写入旧数据；
 * 3. 用 Room 的校验逻辑重新打开并校验 schema（等价于 App 升级后首次打开旧库）；
 * 4. 确认旧数据还在。
 *
 * 将来出现 v2 时，只需新增一条用例：
 * ```
 * helper.createDatabase(1).use { connection -> ...写入旧数据... }
 * helper.runMigrationsAndValidate(2, listOf(MIGRATION_1_2)).use { connection ->
 *     // 校验迁移后数据与结构
 * }
 * ```
 * 注意：schema JSON 通过 `androidTest.assets` 注入（见 app/build.gradle.kts）。
 */
@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = instrumentation,
        file = instrumentation.targetContext.getDatabasePath(dbName),
        driver = AndroidSQLiteDriver(),
        databaseClass = AppDatabase::class,
    )

    @Before
    fun setUp() {
        instrumentation.targetContext.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        instrumentation.targetContext.deleteDatabase(dbName)
    }

    @Test
    fun schemaV1_validatesAndPreservesData() = runBlocking {
        val created = helper.createDatabase(1)
        created.prepare(
            "INSERT INTO category (id, name, color, sort_order, is_builtin, is_hidden, created_at) " +
                "VALUES (1, '工作', 0, 1, 1, 0, 1000)"
        ).use { it.step() }
        created.prepare(
            "INSERT INTO task (id, title, category_id, status, version, is_deleted, created_at, updated_at) " +
                "VALUES (1, '老任务', 1, 0, 1, 0, 1000, 1000)"
        ).use { it.step() }
        created.close()

        // 等价于 App 升级后第一次打开旧库：Room 会用 entity 结构校验 v1 schema
        val validated = helper.runMigrationsAndValidate(1, emptyList())
        validated.prepare("SELECT title FROM task WHERE id = 1").use { stmt ->
            assertTrue(stmt.step())
            assertEquals("老任务", stmt.getText(0))
        }
        validated.close()
    }
}
