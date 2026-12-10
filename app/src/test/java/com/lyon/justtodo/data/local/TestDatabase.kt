package com.lyon.justtodo.data.local

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/**
 * JVM 单元测试专用的内存数据库。
 *
 * Room 3 是 KMP 框架，测试里使用 BundledSQLiteDriver（jvm 构件）就能在开发机上跑真实 SQLite，
 * 不需要模拟器；生产环境仍然使用 AndroidSQLiteDriver。
 *
 * 每个测试用例新建一个库，互不污染；同时它和真实库共用同一份 Room 生成的实现，
 * 因此能验证建表、约束、索引、查询 SQL 与事务。
 */
internal fun createTestDatabase(): AppDatabase =
    Room.inMemoryDatabaseBuilder<AppDatabase> { AppDatabase_Impl() }
        .setDriver(BundledSQLiteDriver())
        .build()
