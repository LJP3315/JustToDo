package com.lyon.justtodo.data.local

import androidx.room3.Database
import androidx.room3.RoomDatabase
import com.lyon.justtodo.data.local.dao.CategoryDao
import com.lyon.justtodo.data.local.dao.SettingDao
import com.lyon.justtodo.data.local.dao.TaskDao
import com.lyon.justtodo.data.local.dao.TaskHistoryDao
import com.lyon.justtodo.data.local.entity.CategoryEntity
import com.lyon.justtodo.data.local.entity.SettingEntity
import com.lyon.justtodo.data.local.entity.TaskEntity
import com.lyon.justtodo.data.local.entity.TaskHistoryEntity

/**
 * 应用数据库，按需求文档第六章第二节建立四张 v1 表：
 * category、task、task_history、setting。
 *
 * shared_task 仅 EF-2 实施时才需要，本版本不建表。
 *
 * schema 版本从 1 开始；后续升级必须提供 Migration（ALTER TABLE），
 * 禁止直接删库重建（需求文档 6.4）。
 */
@Database(
    entities = [
        CategoryEntity::class,
        TaskEntity::class,
        TaskHistoryEntity::class,
        SettingEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun categoryDao(): CategoryDao

    abstract fun taskDao(): TaskDao

    abstract fun taskHistoryDao(): TaskHistoryDao

    abstract fun settingDao(): SettingDao
}
