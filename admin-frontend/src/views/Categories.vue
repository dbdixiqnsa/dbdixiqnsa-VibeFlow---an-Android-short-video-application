<template>
  <div class="categories-page">
    <!-- 页面标题 -->
    <div class="page-header">
      <div class="flex justify-between items-center">
        <a-button type="primary" @click="showCreateModal" v-if="canManage">
          <template #icon><PlusOutlined /></template>
          新建分类
        </a-button>
      </div>
    </div>

    <!-- 筛选组件 -->
    <div class="filter-section">
      <div class="filter-row">
        <div class="filter-item">
          <label class="filter-label">搜索分类:</label>
          <a-input
            v-model:value="filters.keyword"
            placeholder="请输入分类名称"
            class="filter-input"
            allow-clear
            :disabled="loading"
            @pressEnter="handleSearch"
          >
            <template #prefix>
              <SearchOutlined />
            </template>
          </a-input>
        </div>

        <div class="filter-item">
          <label class="filter-label">排序方式:</label>
          <a-select
            v-model:value="filters.sortBy"
            class="filter-select"
            :disabled="loading"
            @change="handleSortChange"
          >
            <a-select-option value="createdAt">创建时间</a-select-option>
            <a-select-option value="usageCount">使用商家数</a-select-option>
          </a-select>
        </div>

        <div class="filter-item">
          <label class="filter-label">排序顺序:</label>
          <a-select
            v-model:value="filters.sortOrder"
            class="filter-select"
            :disabled="loading"
            @change="handleSortChange"
          >
            <a-select-option value="desc">降序</a-select-option>
            <a-select-option value="asc">升序</a-select-option>
          </a-select>
        </div>

        <div class="filter-actions">
          <a-button @click="handleReset" class="reset-btn" :disabled="loading">
            <template #icon><ReloadOutlined /></template>
            重置
          </a-button>
        </div>
      </div>
    </div>

    <!-- 分类列表 -->
    <div class="categories-content">
      <div class="categories-list">
        <!-- 加载状态骨架屏 -->
        <div v-if="loading" v-for="i in pagination.size" :key="`loading-${i}`" class="category-item loading-skeleton">
          <div class="category-row">
            <div class="category-info">
              <div class="category-details">
                <div class="skeleton-text skeleton-title"></div>
                <div class="category-meta">
                  <div class="skeleton-text skeleton-desc"></div>
                </div>
                <div class="category-stats">
                  <div class="skeleton-text skeleton-stats"></div>
                  <div class="skeleton-text skeleton-stats"></div>
                </div>
              </div>
            </div>
            <div class="category-actions">
              <div class="skeleton-button"></div>
              <div class="skeleton-button"></div>
              <div class="skeleton-button"></div>
            </div>
          </div>
        </div>

        <!-- 实际数据列表 -->
        <div v-else v-for="category in categoriesTree" :key="category.id" class="category-item">
          <div class="category-row" :class="{ 'category-disabled': category.isActive === 0 }">
            <div class="category-info">
              <div class="category-details">
                <div class="category-name">{{ category.name }}</div>
                <div class="category-meta" v-if="category.description">
                  <span class="category-desc">{{ category.description }}</span>
                </div>
                <div class="category-stats">
                  <span class="usage-count">使用: {{ getCategoryUsage(category.id) }} 个店铺</span>
                  <span class="create-time">创建时间: {{ formatDateTime(category.createdAt) }}</span>
                </div>
              </div>
            </div>
            <div class="category-actions">
              <a-button size="small" @click="showEditModal(category)" v-if="canManage">
                <template #icon><EditOutlined /></template>
                编辑
              </a-button>
              <a-button
                size="small"
                :type="category.isActive === 1 ? 'danger' : 'primary'"
                @click="toggleCategoryStatusHandler(category)"
                v-if="canManage"
              >
                <template #icon><component :is="category.isActive === 1 ? StopOutlined : CheckCircleOutlined" /></template>
                {{ category.isActive === 1 ? '禁用' : '启用' }}
              </a-button>
              <a-button size="small" type="danger" @click="showDeleteConfirm(category)" v-if="canManage">
                <template #icon><DeleteOutlined /></template>
                删除
              </a-button>
            </div>
          </div>
        </div>

        <!-- 空状态 -->
        <div v-if="categoriesTree.length === 0 && !loading" class="empty-state">
          <div class="empty-text">暂无商品分类</div>
          <a-button type="primary" @click="showCreateModal" v-if="canManage">
            <template #icon><PlusOutlined /></template>
            创建第一个分类
          </a-button>
        </div>

        <!-- 显示禁用分类的提示 -->
        <div v-if="categoriesTree.filter(cat => cat.isActive === 0).length > 0" class="disabled-categories-notice">
          <span class="notice-text">禁用的分类以灰色显示</span>
        </div>
      </div>

      <!-- 分页组件 -->
      <div v-if="pagination.total > 0 || loading" class="pagination-section">
        <PaginationControls
          :current="pagination.current"
          :page-size="pagination.size"
          :total="pagination.total"
          :disabled="loading"
          @update:current="handlePageChange"
          @update:page-size="handlePageSizeChange"
          @change="handlePageChange"
          @size-change="handlePageSizeChange"
        />
      </div>
    </div>

    <!-- 创建/编辑分类模态框 -->
    <Modal
      v-model:visible="categoryModalVisible"
      :title="editingCategory ? '编辑分类' : '创建分类'"
      :ok-loading="submitting"
      ok-text="确定"
      cancel-text="取消"
      @ok="handleCategorySubmit"
      @cancel="closeCategoryModal"
    >
      <a-form :model="categoryForm" layout="vertical">
        <a-form-item label="分类名称" required>
          <a-input
            v-model:value="categoryForm.name"
            placeholder="请输入分类名称"
            :maxlength="15"
            show-count
          />
        </a-form-item>

        <a-form-item label="描述（可选）">
          <a-textarea
            v-model:value="categoryForm.description"
            placeholder="请输入分类描述（可选）"
            :rows="3"
            :maxlength="500"
            show-count
          />
        </a-form-item>
      </a-form>
    </Modal>

    <!-- 删除确认模态框 -->
    <Modal
      v-model:visible="deleteModalVisible"
      title="确认删除"
      :ok-loading="deleting"
      ok-type="danger"
      ok-text="删除"
      cancel-text="取消"
      @ok="confirmDelete"
      @cancel="cancelDelete"
    >
      <div class="delete-confirm">
        <div class="delete-warning">
          <ExclamationCircleOutlined class="warning-icon" />
          <div class="warning-content">
            <div class="warning-title">确定要删除分类 "{{ deletingCategory?.name }}" 吗？</div>
            <div class="warning-desc">
              <p>此操作不可恢复，将会：</p>
              <ul>
                <li>删除该分类及其所有子分类</li>
                <li>移除所有店铺对该分类的选择</li>
              </ul>
            </div>
          </div>
        </div>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed, watch, onBeforeUnmount } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { useAuthStore } from '../stores/auth'
import {
  getCategories,
  getCategoriesWithUsage,
  createCategory,
  updateCategory,
  deleteCategory,
  toggleCategoryStatus,
  Category
} from '../api/categories'
import {
  PlusOutlined,
  EditOutlined,
  DeleteOutlined,
  StopOutlined,
  CheckCircleOutlined,
  ExclamationCircleOutlined,
  SearchOutlined,
  ReloadOutlined
} from '@ant-design/icons-vue'
import PaginationControls from '../components/PaginationControls.vue'

// 权限检查
const authStore = useAuthStore()
const canManage = computed(() => authStore.hasPermission('system.admin'))

// 数据状态
const loading = ref(false)
const categoriesTree = ref<Category[]>([])
const categoryUsageMap = ref<Map<number, number>>(new Map())

// 请求取消控制
let abortController: AbortController | null = null

// 分页状态
interface PaginationState {
  current: number
  size: number
  total: number
}

const pagination = reactive<PaginationState>({
  current: 1,
  size: 10,
  total: 0
})

// 筛选状态
const filters = reactive({
  keyword: '',
  sortBy: 'createdAt',
  sortOrder: 'desc'
})

// 模态框状态
const categoryModalVisible = ref(false)
const deleteModalVisible = ref(false)
const submitting = ref(false)
const deleting = ref(false)

// 编辑状态
const editingCategory = ref<Category | null>(null)
const deletingCategory = ref<Category | null>(null)

// 表单数据
const categoryForm = reactive({
  name: '',
  description: ''
})



// 获取分类使用统计
const getCategoryUsage = (categoryId: number) => {
  return categoryUsageMap.value.get(categoryId) || 0
}

// 格式化日期时间
const formatDateTime = (dateTimeStr: string) => {
  if (!dateTimeStr) return ''
  const date = new Date(dateTimeStr)

  // 格式化为 YYYY-MM-DD HH:mm:ss 格式
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  const hours = String(date.getHours()).padStart(2, '0')
  const minutes = String(date.getMinutes()).padStart(2, '0')
  const seconds = String(date.getSeconds()).padStart(2, '0')

  return `${year}-${month}-${day} ${hours}:${minutes}:${seconds}`
}


// 加载分类数据
const loadCategories = async () => {
  // 取消之前的请求
  if (abortController) {
    abortController.abort()
  }

  // 创建新的AbortController
  abortController = new AbortController()
  const signal = abortController.signal

  try {
    loading.value = true
    // 使用优化后的批量查询API，一次获取所有分类和它们的使用统计
    const response = await getCategoriesWithUsage(0, 1000, signal)

    // 检查是否已被取消
    if (signal.aborted) return

    const categories = response.categories

    // 构建使用统计映射（现在数据已经在API返回中包含了）
    const usageMap = new Map<number, number>()
    for (const cat of categories) {
      usageMap.set(cat.id, cat.usageCount || 0)
    }
    categoryUsageMap.value = usageMap

    // 检查是否已被取消
    if (signal.aborted) return

    // 应用筛选和排序
    let filteredCategories = categories

    // 关键词搜索
    if (filters.keyword.trim()) {
      const keyword = filters.keyword.toLowerCase().trim()
      filteredCategories = filteredCategories.filter(cat =>
        cat.name.toLowerCase().includes(keyword)
      )
    }

    // 排序
    filteredCategories.sort((a, b) => {
      let aValue, bValue

      if (filters.sortBy === 'createdAt') {
        aValue = new Date(a.createdAt).getTime()
        bValue = new Date(b.createdAt).getTime()
      } else if (filters.sortBy === 'usageCount') {
        aValue = getCategoryUsage(a.id)
        bValue = getCategoryUsage(b.id)
      } else {
        return 0
      }

      if (filters.sortOrder === 'asc') {
        return aValue - bValue
      } else {
        return bValue - aValue
      }
    })

    // 更新总数
    pagination.total = filteredCategories.length

    // 应用分页
    const startIndex = (pagination.current - 1) * pagination.size
    const endIndex = startIndex + pagination.size
    categoriesTree.value = filteredCategories.slice(startIndex, endIndex)
  } catch (error) {
    // 如果是被取消的请求，不显示错误
    if (signal.aborted) return

    console.error('加载分类失败:', error)
    message.error('加载分类失败')
  } finally {
    // 只有在请求没有被取消时才设置loading为false
    if (!signal.aborted) {
      loading.value = false
    }
  }
}

// 处理搜索
const handleSearch = () => {
  if (loading.value) return // 防止重复请求
  pagination.current = 1 // 搜索时重置到第一页
  loadCategories()
}

// 处理排序变更
const handleSortChange = () => {
  if (loading.value) return // 防止重复请求
  pagination.current = 1 // 排序变更时重置到第一页
  loadCategories()
}

// 处理分页变化
const handlePageChange = (page: number) => {
  if (loading.value) return // 防止重复请求
  pagination.current = page
  loadCategories()
}

const handlePageSizeChange = (size: number) => {
  if (loading.value) return // 防止重复请求
  pagination.size = size
  pagination.current = 1 // 重置到第一页
  loadCategories()
}

// 处理重置筛选
const handleReset = () => {
  if (loading.value) return // 防止重复请求
  filters.keyword = ''
  filters.sortBy = 'createdAt'
  filters.sortOrder = 'desc'
  pagination.current = 1
  loadCategories()
}

// 显示创建模态框
const showCreateModal = () => {
  editingCategory.value = null
  Object.assign(categoryForm, {
    name: '',
    description: ''
  })
  categoryModalVisible.value = true
}

// 显示编辑模态框
const showEditModal = (category: Category) => {
  editingCategory.value = category
  Object.assign(categoryForm, {
    name: category.name,
    description: category.description || ''
  })
  categoryModalVisible.value = true
}

// 关闭分类模态框
const closeCategoryModal = () => {
  categoryModalVisible.value = false
  editingCategory.value = null
  Object.assign(categoryForm, {
    name: '',
    description: ''
  })
}

// 处理分类提交
const handleCategorySubmit = async () => {
  if (!categoryForm.name?.trim()) {
    message.error('请输入分类名称')
    return
  }

  // 描述字段为可选，不再强制要求填写

  try {
    submitting.value = true

    const formData: any = {
      name: categoryForm.name.trim()
    }

    // 处理描述字段：可选字段，如果有内容则设置，否则设置为null
    const trimmedDescription = categoryForm.description?.trim()
    formData.description = trimmedDescription || null

    // 调试信息
    console.log('发送的表单数据:', formData)
    console.log('categoryForm数据:', {
      name: categoryForm.name,
      description: categoryForm.description
    })

    if (editingCategory.value) {
      await updateCategory(editingCategory.value.id, formData)
      message.success('更新成功')
    } else {
      await createCategory(formData)
      message.success('创建成功')
    }

    closeCategoryModal()
    await loadCategories()
  } catch (error: any) {
    console.error('保存分类失败:', error)
    message.error(error.response?.data?.error || '保存失败')
  } finally {
    submitting.value = false
  }
}

// 显示删除确认
const showDeleteConfirm = (category: Category) => {
  deletingCategory.value = category
  deleteModalVisible.value = true
}

// 取消删除
const cancelDelete = () => {
  deleteModalVisible.value = false
  deletingCategory.value = null
}

// 确认删除
const confirmDelete = async () => {
  if (!deletingCategory.value) return

  try {
    deleting.value = true
    await deleteCategory(deletingCategory.value.id)
    message.success('删除成功')
    cancelDelete()
    await loadCategories()
  } catch (error: any) {
    console.error('删除分类失败:', error)
    message.error(error.response?.data?.error || '删除失败')
  } finally {
    deleting.value = false
  }
}

// 切换分类状态
const toggleCategoryStatusHandler = async (category: Category) => {
  try {
    const newStatus = category.isActive === 1 ? 0 : 1
    await toggleCategoryStatus(category.id, newStatus)
    message.success(`${newStatus === 1 ? '启用' : '禁用'}成功`)
    await loadCategories()
  } catch (error: any) {
    console.error('切换状态失败:', error)
    message.error(error.response?.data?.error || '操作失败')
  }
}

// 监听筛选条件变化
watch(
  () => [filters.sortBy, filters.sortOrder],
  () => {
    if (loading.value) return // 防止重复请求
    pagination.current = 1 // 排序变化时重置到第一页
    loadCategories()
  }
)

// 页面初始化
onMounted(() => {
  loadCategories()
})

// 组件卸载时取消请求
onBeforeUnmount(() => {
  if (abortController) {
    abortController.abort()
    abortController = null
  }
})
</script>

<style scoped>
.categories-page {
  padding: 1.5rem;
  height: 100%;
  display: flex;
  flex-direction: column;
}

.page-header {
  margin-bottom: 1.5rem;
}

.page-title {
  font-size: 1.875rem;
  font-weight: 600;
  color: #111827;
  margin-bottom: 0.25rem;
}

.page-description {
  color: #6b7280;
  font-size: 0.875rem;
}

.categories-content {
  flex: 1;
  overflow-y: auto;
}

.categories-list {
  background: white;
  border-radius: 0.5rem;
  border: 1px solid #e5e7eb;
  max-height: 580px;
  overflow-y: auto;
}

.category-item {
  border-bottom: 1px solid #f3f4f6;
}

.category-item:last-child {
  border-bottom: none;
}

.category-row {
  display: flex;
  align-items: center;
  padding: 1rem;
  transition: all 0.2s ease;
  border-bottom: 1px solid #f3f4f6;
}

.category-row:hover {
  background-color: #f9fafb;
}

.category-row:last-child {
  border-bottom: none;
}

.category-disabled {
  opacity: 0.6;
  background-color: #f9fafb;
}

.category-info {
  flex: 1;
  display: flex;
  align-items: flex-start;
  flex-direction: column;
}

.category-details {
  flex: 1;
  min-width: 0;
}

.category-name {
  font-size: 1rem;
  font-weight: 600;
  color: #111827;
  margin-bottom: 0.25rem;
}

.category-meta {
  display: flex;
  align-items: center;
  gap: 1rem;
  font-size: 0.875rem;
  color: #6b7280;
}

.category-desc {
  flex: 1;
  color: #9ca3af;
}

.category-stats {
  display: flex;
  gap: 0.75rem;
}

.usage-count,
.sort-order {
  color: #6b7280;
}

.category-actions {
  display: flex;
  gap: 0.5rem;
  flex-shrink: 0;
}

.empty-state {
  text-align: center;
  padding: 3rem;
}

.empty-text {
  font-size: 1.125rem;
  color: #6b7280;
  margin-bottom: 1.5rem;
}

.delete-confirm {
  padding: 1rem 0;
}

.delete-warning {
  display: flex;
  gap: 1rem;
  align-items: flex-start;
}

.warning-icon {
  color: #f59e0b;
  font-size: 1.25rem;
  flex-shrink: 0;
  margin-top: 0.125rem;
}

.warning-content {
  flex: 1;
}

.warning-title {
  font-weight: 600;
  color: #111827;
  margin-bottom: 0.5rem;
}

.warning-desc {
  color: #6b7280;
}

.warning-desc ul {
  margin: 0.5rem 0;
  padding-left: 1.25rem;
}

.warning-desc li {
  margin-bottom: 0.25rem;
}

.form-hint {
  font-size: 0.75rem;
  color: #9ca3af;
  margin-top: 0.25rem;
}

/* 禁用分类提示样式 */
.disabled-categories-notice {
  margin-top: 1rem;
  padding: 0.75rem;
  background: #fef3c7;
  border: 1px solid #f59e0b;
  border-radius: 0.375rem;
  text-align: center;
}

.notice-text {
  color: #92400e;
  font-size: 0.875rem;
  font-weight: 500;
}

/* 筛选组件样式 */
.filter-section {
  margin-bottom: 1.5rem;
  padding: 1rem;
  background: white;
  border-radius: 0.5rem;
  border: 1px solid #e5e7eb;
}

.filter-row {
  display: flex;
  gap: 1rem;
  align-items: center;
  flex-wrap: wrap;
}

.filter-item {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.filter-label {
  font-size: 0.875rem;
  font-weight: 500;
  color: #374151;
  white-space: nowrap;
  min-width: 80px;
}

.filter-input {
  width: 200px;
}

.filter-select {
  width: 120px;
}

.filter-actions {
  margin-left: auto;
}

.reset-btn {
  background: #f3f4f6;
  border-color: #d1d5db;
  color: #374151;
}

.reset-btn:hover {
  background: #e5e7eb;
  border-color: #9ca3af;
  color: #111827;
}

/* 加载骨架屏样式 */
.loading-skeleton {
  pointer-events: none;
}

.skeleton-text {
  background: linear-gradient(90deg, #f0f0f0 25%, #e0e0e0 50%, #f0f0f0 75%);
  background-size: 200% 100%;
  animation: skeleton-loading 1.5s infinite;
  border-radius: 4px;
}

.skeleton-title {
  height: 20px;
  width: 200px;
  margin-bottom: 8px;
}

.skeleton-desc {
  height: 16px;
  width: 300px;
  margin-bottom: 8px;
}

.skeleton-stats {
  height: 14px;
  width: 120px;
  margin-right: 16px;
  display: inline-block;
}

.skeleton-button {
  width: 60px;
  height: 28px;
  background: #f0f0f0;
  border-radius: 4px;
  display: inline-block;
  margin-right: 8px;
  animation: skeleton-loading 1.5s infinite;
}

@keyframes skeleton-loading {
  0% {
    background-position: 200% 0;
  }
  100% {
    background-position: -200% 0;
  }
}

/* 响应式设计 */
@media (max-width: 768px) {
  .categories-page {
    padding: 1rem;
  }

  .category-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 0.75rem;
  }

  .category-actions {
    width: 100%;
    justify-content: flex-end;
  }

  .filter-row {
    flex-direction: column;
    align-items: stretch;
    gap: 0.75rem;
  }

  .filter-item {
    width: 100%;
  }

  .filter-input,
  .filter-select {
    width: 100%;
  }

  .filter-actions {
    margin-left: 0;
    margin-top: 0.5rem;
  }
}

/* 创建时间样式 */
.create-time {
  color: #9ca3af;
  font-size: 0.75rem;
  margin-left: 1rem;
}

/* 分页组件样式 - 相对定位显示在列表底部 */
.pagination-section {
  margin-top: 1.5rem;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 1rem 0;
}

.pagination-section > * {
  width: 100%;
  max-width: none;
  display: flex;
  justify-content: center;
}

/* 调整分页组件显示 */
.pagination-section ::v-deep .el-pagination {
  margin: 0 auto;
  display: inline-flex;
}

</style>