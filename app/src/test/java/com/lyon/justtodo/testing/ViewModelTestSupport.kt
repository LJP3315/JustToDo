package com.lyon.justtodo.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel

/**
 * 测试收尾：取消 ViewModel 的协程作用域，等价于界面销毁时框架调用 clear()。
 *
 * `stateIn(WhileSubscribed)` 与 `viewModelScope.launch` 的协程挂在 viewModelScope 上，
 * 测试方法结束时不会自动结束。如果 tearDown 随后关闭内存数据库，还在执行的查询会抛
 * IllegalStateException；此时 ViewModel 的 Job 仍然活动，异常就成了「无人接管的协程异常」，
 * 被 kotlinx-coroutines-test 缓存并抛给同一个 JVM 里下一个用例
 * （表现为 UncaughtExceptionsBeforeTest，CI 上时序不同才偶发）。
 *
 * 各 ViewModel 测试必须在 `db.close()` 之前调用本方法。
 */
fun ViewModel.cancelViewModelScopeForTest() {
    viewModelScope.cancel()
}
