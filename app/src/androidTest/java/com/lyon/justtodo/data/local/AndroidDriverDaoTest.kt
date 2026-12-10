package com.lyon.justtodo.data.local

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.domain.model.TaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 真机/模拟器上的 DAO 测试。
 *
 * 与 JVM 单测不同，这里使用生产环境同款 [AndroidSQLiteDriver] + 真实文件数据库，
 * 覆盖 JVM 测试模拟不到的「Android SQLite 驱动、WAL、真实文件读写」路径。
 *
 * 运行：`gradlew :app:connectedDebugAndroidTest`
 */
@RunWith(AndroidJUnit4::class)
class AndroidDriverDaoTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private var categoryId = 0L

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(DB_NAME)
        db = Room.databaseBuilder<AppDatabase>(context, DB_NAME)
            .setDriver(AndroidSQLiteDriver())
            .build()
        categoryId = db.categoryDao().insert(
            CategoryEntity(name = "工作", color = 0, sortOrder = 0, isBuiltin = 1, createdAt = 0L)
        )
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(DB_NAME)
    }

    @Test
    fun createAndToggle_persistsThroughRealAndroidSqlite() = runBlocking {
        val id = createTask("真机任务")

        db.taskDao().toggleStatusWithHistory(id, 2_000L)

        val task = db.taskDao().getById(id)!!
        assertEquals(TaskStatus.COMPLETED, task.status)
        assertEquals(2_000L, task.completedAt)
        assertEquals(2, task.version)

        val history = db.taskHistoryDao().observeForTask(id).first()
        assertEquals(listOf("status", "create"), history.map { it.changeType })
        assertEquals("0" to "2", history[0].fromValue to history[0].toValue)
    }

    @Test
    fun softDelete_hidesTaskButKeepsRowAndHistory() = runBlocking {
        val id = createTask("待删除任务")

        db.taskDao().softDeleteWithHistory(id, 2_000L)

        assertTrue(db.taskDao().observeTasks().first().isEmpty())
        val row = db.taskDao().getById(id)!!
        assertEquals(1, row.isDeleted)
        assertEquals(2, row.version)

        val history = db.taskHistoryDao().observeForTask(id).first()
        assertEquals("delete", history[0].changeType)
    }

    private suspend fun createTask(title: String): Long {
        val now = 1_000L
        return db.taskDao().createWithHistory(
            TaskEntity(title = title, categoryId = categoryId, createdAt = now, updatedAt = now),
            now
        )
    }

    private companion object {
        const val DB_NAME = "android-driver-test.db"
    }
}
