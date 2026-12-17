package com.lyon.justtodo.ui.category

import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.data.local.AppDatabase
import com.lyon.justtodo.data.local.createTestDatabase
import com.lyon.justtodo.domain.model.CategoryRules
import com.lyon.justtodo.domain.model.TaskDraft
import com.lyon.justtodo.testing.cancelViewModelScopeForTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 分类管理页 ViewModel 集成测试（T20 / T21）：
 * 用真实内存库验证弹窗状态、校验错误回填、删除二次确认与排序。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CategoryManagementViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository
    private val viewModels = mutableListOf<CategoryManagementViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        db = createTestDatabase()
        repository = AppRepository(db)
    }

    @After
    fun tearDown() {
        // 先停掉 ViewModel 协程再关库，避免关库后的查询变成未捕获异常泄漏到别的用例。
        viewModels.forEach { it.cancelViewModelScopeForTest() }
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun createLoadedViewModel(): CategoryManagementViewModel {
        repository.seedIfEmpty()
        val vm = CategoryManagementViewModel(repository).also { viewModels += it }
        vm.uiState.first { it.loaded }
        return vm
    }

    @Test
    fun init_loadsAllCategoriesWithCounts() = runTest(dispatcher) {
        val vm = createLoadedViewModel()

        val names = vm.uiState.value.categories.map { it.name }
        assertEquals(listOf("工作", "学习", "生活"), names)
        assertTrue(vm.uiState.value.categories.all { it.isBuiltin })
    }

    @Test
    fun confirmEditor_duplicateNameKeepsDialogOpenWithError() = runTest(dispatcher) {
        val vm = createLoadedViewModel()
        vm.openAddDialog()
        vm.onNameChange("学习")

        vm.confirmEditor()

        val state = vm.uiState.first { state -> state.editor?.nameError != null }
        assertEquals("已存在同名分类", state.editor?.nameError)
        assertFalse(state.saving)
        // 名称继续编辑时清空错误
        vm.onNameChange("学习计划")
        assertNull(vm.uiState.value.editor?.nameError)
    }

    @Test
    fun confirmEditor_createsCustomCategoryAndClosesDialog() = runTest(dispatcher) {
        val vm = createLoadedViewModel()
        vm.openAddDialog()
        assertNotNull(vm.uiState.value.editor)
        assertEquals(CategoryRules.COLOR_PRESETS.first(), vm.uiState.value.editor?.color)
        vm.onNameChange("健身")
        vm.onColorChange(CategoryRules.COLOR_PRESETS[1])

        vm.confirmEditor()

        val state = vm.uiState.first { it.editor == null && it.categories.any { c -> c.name == "健身" } }
        val fitness = state.categories.first { it.name == "健身" }
        assertFalse(fitness.isBuiltin)
        assertEquals(CategoryRules.COLOR_PRESETS[1], fitness.color)
    }

    @Test
    fun openEditDialogOnBuiltin_allowsRecolorOnly() = runTest(dispatcher) {
        val vm = createLoadedViewModel()
        val work = vm.uiState.value.categories.first { it.name == "工作" }
        vm.openEditDialog(work)
        assertEquals(true, vm.uiState.value.editor?.isBuiltin)

        // 改名会被 Repository 拒绝，错误留在弹窗
        vm.onNameChange("上班")
        vm.confirmEditor()
        val errorState = vm.uiState.first { it.editor?.nameError != null }
        assertEquals("内置分类不能改名", errorState.editor?.nameError)

        // 改回原名只改颜色可以保存
        vm.onNameChange("工作")
        vm.onColorChange(CategoryRules.COLOR_PRESETS[4])
        vm.confirmEditor()
        val saved = vm.uiState.first { state ->
            state.editor == null && state.categories.first { it.name == "工作" }.color == CategoryRules.COLOR_PRESETS[4]
        }
        assertTrue(saved.categories.first { it.name == "工作" }.isBuiltin)
    }

    @Test
    fun requestDelete_builtinAndFallbackShowMessageWithoutDialog() = runTest(dispatcher) {
        val vm = createLoadedViewModel()
        val study = vm.uiState.value.categories.first { it.name == "学习" }

        vm.requestDelete(study)

        assertEquals("内置分类不能删除", vm.uiState.value.message)
        assertNull(vm.uiState.value.pendingDelete)
        vm.clearMessage()

        val fallback = study.copy(
            category = study.category.copy(name = CategoryRules.FALLBACK_NAME, isBuiltin = true),
        )
        vm.requestDelete(fallback)
        assertEquals("「其他」分类不能删除", vm.uiState.value.message)
        assertNull(vm.uiState.value.pendingDelete)
    }

    @Test
    fun confirmDelete_customCategoryMigratesTasksAndClosesDialog() = runTest(dispatcher) {
        val vm = createLoadedViewModel()
        repository.addCategory("健身", CategoryRules.COLOR_PRESETS[1])
        val fitnessId = db.categoryDao().getByName("健身")!!.id
        repeat(3) { index ->
            repository.addTask(TaskDraft(title = "健身 $index", categoryId = fitnessId))
        }
        vm.uiState.first { state -> state.categories.firstOrNull { it.id == fitnessId }?.totalCount == 3 }

        vm.requestDelete(vm.uiState.value.categories.first { it.id == fitnessId })
        val pending = vm.uiState.value.pendingDelete
        assertNotNull(pending)
        assertEquals(3, pending?.totalCount)

        vm.confirmDelete()

        val state = vm.uiState.first { state ->
            state.pendingDelete == null && state.categories.none { it.id == fitnessId }
        }
        val fallback = state.categories.first { it.name == CategoryRules.FALLBACK_NAME }
        assertEquals(3, fallback.activeCount)
        assertEquals(3, fallback.totalCount)
        assertTrue(fallback.isBuiltin)
        assertNull(state.message)
    }

    @Test
    fun moveDownAndUp_reordersCategories() = runTest(dispatcher) {
        val vm = createLoadedViewModel()
        val workId = vm.uiState.value.categories.first { it.name == "工作" }.id

        vm.moveDown(workId)

        vm.uiState.first { it.categories.map { c -> c.name } == listOf("学习", "工作", "生活") }
        vm.moveUp(workId)
        vm.uiState.first { it.categories.map { c -> c.name } == listOf("工作", "学习", "生活") }
    }
}
