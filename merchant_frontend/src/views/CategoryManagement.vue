<template>
  <div class="category-management">
    <el-card>
      <template #header>
        <div class="card-header">
          <div class="header-content">
            <span>分类管理</span>
            <div class="category-stats">
              <el-tag type="info" size="small">
                店铺分类: {{ storeCategories.length }}/20
              </el-tag>
              <el-tag type="success" size="small" style="margin-left: 8px;">
                系统分类: {{ adminCategories.length }}
              </el-tag>
            </div>
          </div>
        </div>
      </template>

      <!-- 标签页切换 -->
      <el-tabs v-model="activeTab" @tab-click="handleTabClick">
        <!-- 店铺分类管理 -->
        <el-tab-pane label="店铺分类" name="store">
          <div class="tab-content">
            <div class="action-bar">
              <el-button type="primary" @click="showAddStoreCategoryDialog" :disabled="storeCategories.length >= 20">
                <el-icon><Plus /></el-icon>
                添加分类
              </el-button>
            </div>

            <el-table
              :data="storeCategories"
              style="width: 100%"
              :loading="storeCategoriesLoading"
              empty-text="暂无店铺分类"
            >
              <el-table-column prop="name" label="分类名称" width="300">
                <template #default="scope">
                  <el-tag size="large">{{ scope.row.name }}</el-tag>
                </template>
              </el-table-column>

              <el-table-column prop="product_count" label="商品数量">
                <template #default="scope">
                  <span>{{ scope.row.product_count }}</span>
                </template>
              </el-table-column>

              <el-table-column prop="created_at" label="创建时间" width="180">
                <template #default="scope">
                  {{ formatDate(scope.row.created_at) }}
                </template>
              </el-table-column>

              <el-table-column label="操作" width="120">
                <template #default="scope">
                  <el-button
                    type="danger"
                    size="small"
                    @click="handleDeleteStoreCategory(scope.row.name)"
                    :disabled="scope.row.product_count > 0"
                  >
                    删除
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <!-- 系统分类展示 -->
        <el-tab-pane label="系统分类" name="admin">
          <div class="tab-content">
            <div class="section-header">
              <h3>系统分类</h3>
              <p class="section-desc">管理员创建的全局商品分类，商家可以直接使用这些分类</p>
            </div>

            <div class="admin-categories-grid">
              <div
                v-for="category in adminCategories"
                :key="category.id"
                class="admin-category-card"
              >
                <div class="card-header">
                  <div class="category-info">
                    <h4 class="category-name">{{ category.name }}</h4>
                    <el-tag size="small" type="info" class="system-tag">系统</el-tag>
                  </div>
                </div>

                <div class="card-body">
                  <p class="category-desc" v-if="category.description">{{ category.description }}</p>
                  <div class="category-meta">
                    <span class="meta-item">创建者: {{ category.createdByUserName || '管理员' }}</span>
                    <span class="meta-item">创建时间: {{ formatDate(category.created_at) }}</span>
                  </div>
                </div>
              </div>

              <div v-if="adminCategories.length === 0 && !adminCategoriesLoading" class="empty-state">
                <p>暂无可用的系统分类</p>
              </div>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 添加店铺分类对话框 -->
    <el-dialog
      v-model="addStoreCategoryDialogVisible"
      title="添加店铺分类"
      width="400px"
      @close="resetAddStoreCategoryForm"
    >
      <el-form
        ref="addStoreCategoryFormRef"
        :model="addStoreCategoryForm"
        :rules="addStoreCategoryRules"
        label-width="80px"
      >
        <el-form-item label="分类名称" prop="name">
          <el-input
            v-model="addStoreCategoryForm.name"
            placeholder="请输入分类名称"
            maxlength="10"
            show-word-limit
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="addStoreCategoryDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="addingStoreCategory" @click="handleAddStoreCategory">
            确定
          </el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  categoryApi,
  type Category,
  type AdminCategory,
  type StoreAdminCategoryMapping
} from '../api/category'

const activeTab = ref('store')

// 店铺分类数据
const storeCategories = ref<Category[]>([])
const storeCategoriesLoading = ref(false)

// 管理员分类数据
const adminCategories = ref<AdminCategory[]>([])
const adminCategoriesLoading = ref(false)

// 添加店铺分类相关
const addStoreCategoryDialogVisible = ref(false)
const addStoreCategoryFormRef = ref()
const addingStoreCategory = ref(false)

const addStoreCategoryForm = reactive({
  name: ''
})

const addStoreCategoryRules = {
  name: [
    { required: true, message: '请输入分类名称', trigger: 'blur' },
    { min: 1, max: 10, message: '分类名称长度应在1-10个字符之间', trigger: 'blur' },
    {
      pattern: /^[^\s]+$/,
      message: '分类名称不能包含空格',
      trigger: 'blur'
    }
  ]
}

// 加载店铺分类
const loadStoreCategories = async () => {
  storeCategoriesLoading.value = true
  try {
    const response = await categoryApi.getCategories()
    storeCategories.value = response.categories
  } catch (error: any) {
    console.error('加载店铺分类失败:', error)
    ElMessage.error('加载店铺分类失败')
  } finally {
    storeCategoriesLoading.value = false
  }
}

// 加载管理员分类
const loadAdminCategories = async () => {
  adminCategoriesLoading.value = true
  try {
    const adminResponse = await categoryApi.getAdminCategories()
    adminCategories.value = adminResponse.categories
  } catch (error: any) {
    console.error('加载管理员分类失败:', error)
    ElMessage.error('加载管理员分类失败')
  } finally {
    adminCategoriesLoading.value = false
  }
}

// 添加店铺分类
const showAddStoreCategoryDialog = () => {
  addStoreCategoryDialogVisible.value = true
}

const resetAddStoreCategoryForm = () => {
  addStoreCategoryForm.name = ''
}

const handleAddStoreCategory = async () => {
  if (!addStoreCategoryFormRef.value) return

  try {
    await addStoreCategoryFormRef.value.validate()
  } catch {
    return
  }

  // 检查是否超过最大分类数量限制
  if (storeCategories.value.length >= 20) {
    ElMessage.error('每个商家最多只能创建20个分类')
    return
  }

  // 检查分类是否已存在
  if (storeCategories.value.some(cat => cat.name === addStoreCategoryForm.name.trim())) {
    ElMessage.error('该分类已存在')
    return
  }

  addingStoreCategory.value = true

  try {
    await categoryApi.addCategory(addStoreCategoryForm.name.trim())
    ElMessage.success('分类添加成功')
    addStoreCategoryDialogVisible.value = false
    await loadStoreCategories()
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '添加分类失败')
  } finally {
    addingStoreCategory.value = false
  }
}

// 删除店铺分类
const handleDeleteStoreCategory = async (categoryName: string) => {
  const category = storeCategories.value.find(c => c.name === categoryName)
  if (!category) {
    ElMessage.error('分类不存在')
    return
  }

  if (category.product_count > 0) {
    ElMessage.error('该分类下还有商品，无法删除')
    return
  }

  try {
    await ElMessageBox.confirm(
      `确定要删除分类"${categoryName}"吗？此操作不可恢复。`,
      '确认删除',
      {
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    await categoryApi.deleteCategory(categoryName)
    ElMessage.success('分类删除成功')
    await loadStoreCategories()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.response?.data?.error || '删除分类失败')
    }
  }
}

// 标签页切换
const handleTabClick = async (tab: any) => {
  if (tab.props.name === 'admin' && adminCategories.value.length === 0) {
    await loadAdminCategories()
  }
}

// 格式化日期
const formatDate = (dateString: string) => {
  if (!dateString) return '-'
  return new Date(dateString).toLocaleString('zh-CN')
}

// 页面初始化
onMounted(async () => {
  // 立即加载店铺分类（用户最关心）
  await loadStoreCategories()

  // 延迟加载管理员分类（优先级较低）
  if ('requestIdleCallback' in window) {
    requestIdleCallback(async () => {
      await loadAdminCategories()
    }, { timeout: 500 })
  } else {
    setTimeout(async () => {
      await loadAdminCategories()
    }, 200)
  }
})
</script>

<style scoped>
.category-management {
  max-width: 1200px;
  margin: 0 auto;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.header-content {
  display: flex;
  align-items: center;
  gap: 12px;
}

.category-stats {
  display: flex;
  align-items: center;
  gap: 8px;
}

.tab-content {
  padding: 20px 0;
}

.action-bar {
  margin-bottom: 20px;
}

.section-header {
  margin-bottom: 20px;
}

.section-header h3 {
  margin: 0 0 8px 0;
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.section-desc {
  margin: 0;
  font-size: 14px;
  color: #909399;
}

.admin-categories-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(350px, 1fr));
  gap: 16px;
}

.admin-category-card {
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  background: #fff;
  transition: all 0.2s ease;
  overflow: hidden;
}

.admin-category-card:hover {
  border-color: #c0c4cc;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.admin-category-card .card-header {
  padding: 16px 16px 0 16px;
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}

.category-info {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 8px;
}

.category-name {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.system-tag {
  background: #dbeafe;
  color: #1e40af;
  border: 1px solid #bfdbfe;
}

.card-body {
  padding: 12px 16px;
}

.category-desc {
  margin: 0 0 8px 0;
  font-size: 14px;
  color: #606266;
  line-height: 1.5;
}

.category-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.meta-item {
  font-size: 12px;
  color: #909399;
}

.card-footer {
  padding: 0 16px 16px 16px;
}

.empty-state {
  grid-column: 1 / -1;
  text-align: center;
  padding: 40px;
  color: #909399;
}

.empty-state p {
  margin: 0;
  font-size: 14px;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>