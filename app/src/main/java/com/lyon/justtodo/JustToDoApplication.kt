package com.lyon.justtodo

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.domain.reminder.ReminderScheduler
import com.lyon.justtodo.notification.AlarmReminderScheduler
import com.lyon.justtodo.notification.TaskReminderChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 应用入口，负责创建数据库与仓库（手动依赖注入，暂不引入第三方 DI 框架）。
 *
 * 数据库使用 Room 3 的驱动模式：Android 端由 [AndroidSQLiteDriver] 包装系统内置 SQLite，
 * 因此不需要额外打包 SQLite 原生库。
 */
class JustToDoApplication : Application() {

    /** 应用级协程作用域，只用于启动期的种子数据写入等一次性任务。 */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 数据库懒加载：首次访问时才真正打开连接，避免拖慢 Application.onCreate。 */
    private val database: AppDatabase by lazy {
        Room.databaseBuilder<AppDatabase>(this, DATABASE_NAME)
            .setDriver(AndroidSQLiteDriver())
            .build()
    }

    /** 任务提醒调度器：仓库在任务增删改后通过它登记或取消系统闹钟。 */
    private val reminderScheduler: ReminderScheduler by lazy { AlarmReminderScheduler(this) }

    /** 全局唯一的仓库实例，UI 层通过它读写数据。 */
    val repository: AppRepository by lazy { AppRepository(database, reminderScheduler) }

    override fun onCreate() {
        super.onCreate()
        // 先建通知渠道再谈权限：渠道创建不需要授权，且必须在发第一条通知前存在。
        TaskReminderChannel.create(this)
        applicationScope.launch {
            // 首次安装时写入内置分类与默认设置；已有数据则直接跳过。
            repository.seedIfEmpty()
            // 启动巡检：补排未来 48 小时的提醒，防止进程被杀或重启后闹钟丢失。
            repository.rescheduleUpcomingReminders()
        }
    }

    private companion object {
        const val DATABASE_NAME = "justtodo.db"
    }
}
