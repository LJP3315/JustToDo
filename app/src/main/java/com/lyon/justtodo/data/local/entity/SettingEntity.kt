package com.lyon.justtodo.data.local.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * 设置实体，对应需求文档表 6-4 `setting`（键值对）。
 *
 * 值统一以字符串存储，读取时按需转换类型，便于后续扩展设置项。
 */
@Entity(tableName = "setting")
data class SettingEntity(
    /** 设置项，如 default_remind_offset / notification_enabled / theme。 */
    @PrimaryKey
    @ColumnInfo(name = "key")
    val key: String,

    /** 设置值（字符串）。 */
    @ColumnInfo(name = "value")
    val value: String,
)
