<template>
  <div class="categories">
    <el-card>
      <template #header>
        <div class="card-header">
          <div class="header-content">
            <span>商品分类管理</span>
            <div class="category-count">
              <el-tag type="info" size="small">
                {{ categories.length }}/20
              </el-tag>
              <span class="count-text">个分类</span>
            </div>
          </div>
          <el-button type="primary" @click="addDialogVisible = true" :disabled="categories.length >= 20">
            <el-icon><Plus /></el-icon>
            添加分类
          </el-button>
        </div>
      </template>

      <el-table
        :data="categories"
        style="width: 100%"
        :loading="loading"
        empty-text="暂无分类数据"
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

        <el-table-column label="操作" width="200">
          <template #default="scope">
            <el-button
              type="danger"
              size="small"
              @click="handleDelete(scope.row.name)"
              :disabled="scope.row.product_count > 0"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 添加分类对话框 -->
    <el-dialog
      v-model="addDialogVisible"
      title="添加分类"
      width="400px"
      @close="resetAddForm"
    >
      <el-form
        ref="addFormRef"
        :model="addForm"
        :rules="addRules"
        label-width="80px"
      >
        <el-form-item label="分类名称" prop="name">
          <el-input
            v-model="addForm.name"
            placeholder="请输入分类名称"
            maxlength="10"
            show-word-limit
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="addDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="adding" @click="handleAddCategory">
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
import { categoryApi, Category } from '../api/category'

const categories = ref<Category[]>([])
const loading = ref(false)
const addDialogVisible = ref(false)
const adding = ref(false)
const addFormRef = ref()

const addForm = reactive({
  name: ''
})

const addRules = {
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

// 商品数量现在直接从后端返回，不需要额外计算

const resetAddForm = () => {
  addForm.name = ''
}

const loadCategories = async () => {
  loading.value = true
  try {
    const response = await categoryApi.getCategories()
    categories.value = response.categories
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '加载分类失败')
  } finally {
    loading.value = false
  }
}

// loadProductCounts 函数已移除，商品数量现在直接从后端返回

const handleAddCategory = async () => {
  if (!addFormRef.value) return

  try {
    await addFormRef.value.validate()
  } catch {
    return
  }

  // 检查是否超过最大分类数量限制
  if (categories.value.length >= 20) {
    ElMessage.error('每个商家最多只能创建20个分类')
    return
  }

  // 检查分类是否已存在
  if (categories.value.includes(addForm.name.trim())) {
    ElMessage.error('该分类已存在')
    return
  }

  adding.value = true

  try {
    await categoryApi.addCategory(addForm.name.trim())
    ElMessage.success('分类添加成功')
    addDialogVisible.value = false
    await loadCategories()
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '添加分类失败')
  } finally {
    adding.value = false
  }
}

const handleDelete = async (categoryName: string) => {
  // 查找对应的分类对象以获取商品数量
  const category = categories.value.find(c => c.name === categoryName)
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
    await loadCategories()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.response?.data?.error || '删除分类失败')
    }
  }
}

onMounted(() => {
  // 立即加载分类数据（用户最关心）
  loadCategories()
})
</script>

<style scoped>
.categories {
  max-width: 1000px;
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

.category-count {
  display: flex;
  align-items: center;
  gap: 8px;
}

.count-text {
  font-size: 14px;
  color: #909399;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.el-tag {
  font-size: 14px;
  padding: 4px 12px;
}
</style>