package com.lyon.justtodo.data.local

import com.lyon.justtodo.data.local.dao.SettingDao
import com.lyon.justtodo.data.local.entity.SettingEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** 键值设置表：写入即覆盖。 */
class SettingDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: SettingDao

    @Before
    fun setUp() {
        db = createTestDatabase()
        dao = db.settingDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun put_insertsAndOverwrites() = runBlocking {
        dao.put(SettingEntity(key = "theme", value = "dark"))
        assertEquals("dark", dao.getValue("theme"))

        dao.put(SettingEntity(key = "theme", value = "light"))
        assertEquals("light", dao.getValue("theme"))
    }

    @Test
    fun getValue_missingKey_returnsNull() = runBlocking {
        assertNull(dao.getValue("missing"))
    }
}
