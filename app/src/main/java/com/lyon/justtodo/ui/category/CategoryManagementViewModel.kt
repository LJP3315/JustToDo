package com.lyon.justtodo.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyon.justtodo.data.AppRepository
import com.lyon.justtodo.domain.model.CategoryCount
import com.lyon.justtodo.domain.model.CategoryResult
import com.lyon.justtodo.domain.model.CategoryRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 分类编辑弹窗的表单状态。
 *
 * @property id 编辑已有分类时的 id；null 表示新建
 * @property name 输入框中的名称（提交时由 Repository 去空白并校验）
 * @property color 当前选中的颜色（ARGB）
 * @property isBuiltin 内置分类不可改名，只能改色
 * @property nameError 名称校验失败提示（如重名，AC-2.5）
 */
data class CategoryEditor(
    val id: Long? = null,
    val name: String = "",
    val color: Int = CategoryRules.COLOR_PRESETS.first(),
    val isBuiltin: Boolean = false,
    val nameError: String? = null,
) {
    val isNew: Boolean get() = id == null
}

/**
 * 分类管理页（P4）的界面状态。
 *
 * @property categories 全部分类及任务计数，按排序号升序
 * @property loaded 是否已经从数据库收到第一次分类列表
 * @property editor 当前打开的编辑弹窗；null 表示关闭
 * @property pendingDelete 等待二次确认删除的分类；null 表示无确认框
 * @property message 一次性提示（Snackbar），展示后清空
 * @property saving 是否有写操作进行中，防止重复提交
 */
data class CategoryManagementUiState(
    val categories: List<CategoryCount> = emptyList(),
    val loaded: Boolean = false,
    val editor: CategoryEditor? = null,
    val pendingDelete: CategoryCount? = null,
    val message: String? = null,
    val saving: Boolean = false,
)

/**
 * 分类管理页 ViewModel：新增、改名、改色、排序与删除（T20 / T21）。
 *
 * 写操作全部委托 [AppRepository]，校验失败通过 [CategoryEditor.nameError]
 * 或 [CategoryManagementUiState.message] 反馈给界面。
 */
class CategoryManagementViewModel(private val repository: AppRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(CategoryManagementUiState())
    val uiState: StateFlow<CategoryManagementUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeAllCategoriesWithCount().collect { list ->
                _uiState.update { state ->
                    state.copy(
                        categories = list,
                        loaded = true,
                        // 正在确认删除的分类如果已不存在（例如被其他入口删除），自动关闭确认框
                        pendingDelete = state.pendingDelete?.takeIf { pending ->
                            list.any { it.id == pending.id }
                        },
                    )
                }
            }
        }
    }

    /** 打开「新建分类」弹窗，默认选中预设第一个颜色。 */
    fun openAddDialog() {
        _uiState.update {
            it.copy(editor = CategoryEditor(color = CategoryRules.COLOR_PRESETS.first()))
        }
    }

    /** 打开改名／改色弹窗，回填当前名称与颜色。 */
    fun openEditDialog(category: CategoryCount) {
        _uiState.update {
            it.copy(
                editor = CategoryEditor(
                    id = category.id,
                    name = category.name,
                    color = category.color,
                    isBuiltin = category.isBuiltin,
                )
            )
        }
    }

    fun dismissEditor() {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(editor = null) }
    }

    fun onNameChange(value: String) {
        _uiState.update { state ->
            state.editor?.let { editor ->
                state.copy(editor = editor.copy(name = value, nameError = null))
            } ?: state
        }
    }

    fun onColorChange(color: Int) {
        _uiState.update { state ->
            state.editor?.let { editor ->
                state.copy(editor = editor.copy(color = color))
            } ?: state
        }
    }

    /** 保存弹窗：新建或更新分类；校验失败时把错误留在弹窗里（AC-2.5）。 */
    fun confirmEditor() {
        val editor = _uiState.value.editor ?: return
        if (_uiState.value.saving) return
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true) }
            val result = if (editor.id == null) {
                repository.addCategory(editor.name, editor.color)
            } else {
                repository.updateCategory(editor.id, editor.name, editor.color)
            }
            when (result) {
                CategoryResult.Success -> _uiState.update {
                    it.copy(saving = false, editor = null)
                }

                is CategoryResult.Error -> _uiState.update { state ->
                    state.copy(
                        saving = false,
                        editor = state.editor?.copy(nameError = result.message),
                    )
                }
            }
        }
    }

    /**
     * 请求删除：内置分类与「其他」不可删除，最后一个分类也禁止删除（BR-2.1 / BR-2.3 / T21）。
     * 其余情况弹出二次确认框，确认后迁移任务并删除（BR-2.3）。
     */
    fun requestDelete(category: CategoryCount) {
        when {
            category.name == CategoryRules.FALLBACK_NAME ->
                showMessage("「其他」分类不能删除")

            category.isBuiltin ->
                showMessage("内置分类不能删除")

            _uiState.value.categories.size <= 1 ->
                showMessage("至少保留一个分类")

            else ->
                _uiState.update { it.copy(pendingDelete = category) }
        }
    }

    fun dismissDelete() {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(pendingDelete = null) }
    }

    /** 确认删除：Repository 在同一事务内迁移任务、写历史并删除分类。 */
    fun confirmDelete() {
        val pending = _uiState.value.pendingDelete ?: return
        if (_uiState.value.saving) return
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true) }
            val result = repository.deleteCategory(pending.id)
            _uiState.update { state ->
                state.copy(
                    saving = false,
                    pendingDelete = null,
                    message = (result as? CategoryResult.Error)?.message,
                )
            }
        }
    }

    fun moveUp(id: Long) = move(id, moveUp = true)

    fun moveDown(id: Long) = move(id, moveUp = false)

    private fun move(id: Long, moveUp: Boolean) {
        viewModelScope.launch { repository.moveCategory(id, moveUp) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun showMessage(message: String) {
        _uiState.update { it.copy(message = message) }
    }

    companion object {
        /** 手动依赖注入工厂。 */
        fun factory(repository: AppRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { CategoryManagementViewModel(repository) }
        }
    }
}
