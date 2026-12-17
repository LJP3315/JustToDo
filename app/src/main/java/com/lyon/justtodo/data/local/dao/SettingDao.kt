package com.lyon.justtodo.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.lyon.justtodo.data.local.entity.SettingEntity
import kotlinx.coroutines.flow.Flow

/**
 * 设置表访问入口（表 6-4，键值对）。
 */
@Dao
interface SettingDao {

    /** 读取单个设置项；不存在时返回 null。 */
    @Query("SELECT value FROM setting WHERE key = :key LIMIT 1")
    suspend fun getValue(key: String): String?

    /** 写入或覆盖单个设置项。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(setting: SettingEntity)

    /** 批量写入或覆盖设置项（种子数据使用）。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(settings: List<SettingEntity>)

    /** 观察全部设置项，供设置页与主题跟随实时刷新。 */
    @Query("SELECT * FROM setting")
    fun observeAll(): Flow<List<SettingEntity>>

    /** 清空全部设置项（清空数据时使用）。 */
    @Query("DELETE FROM setting")
    suspend fun clear()
}
