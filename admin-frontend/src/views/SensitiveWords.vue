<template>
  <div class="sensitive-words-container">
    <!-- 搜索栏 -->
    <el-card class="search-card">
      <el-form :inline="true" :model="searchForm" class="search-form">
        <el-form-item label="状态">
          <el-select v-model="searchForm.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="全部" :value="null" />
            <el-option label="启用" :value="1" />
            <el-option label="禁用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="searchForm.keyword" placeholder="敏感词/分类" clearable style="width: 200px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch" :loading="loading">搜索</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 操作栏 -->
    <el-card class="table-card">
      <template #header>
        <div class="card-header">
          <div>
            <el-button type="primary" @click="openAddDialog">新增</el-button>
            <el-button type="danger" :disabled="!hasSelected" @click="handleBatchDelete">批量删除</el-button>
          </div>
          <span>共 {{ total }} 条</span>
        </div>
      </template>

      <!-- 表格 -->
      <div class="table-wrapper">
        <el-table
          v-loading="loading"
          :data="words"
          :max-height="tableMaxHeight"
          @selection-change="handleSelectionChange"
          stripe
          border
          fit
          style="width: 100%"
        >
          <el-table-column type="selection" width="60" :resizable="false" align="center" />
          <el-table-column prop="id" label="ID" min-width="80" align="center" />
          <el-table-column prop="word" label="敏感词" min-width="150" show-overflow-tooltip />
          <el-table-column prop="category" label="分类" min-width="100" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.category" size="small">{{ row.category }}</el-tag>
              <span v-else class="text-gray">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="status" label="状态" min-width="80" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
                {{ row.status === 1 ? '启用' : '禁用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="创建时间" min-width="160" align="center">
            <template #default="{ row }">
              {{ formatDate(row.createdAt) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right" :resizable="false" align="center">
            <template #default="{ row }">
              <el-button type="primary" link @click="openEditDialog(row)">编辑</el-button>
              <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-card>

    <!-- 分页 -->
    <div class="pagination-fixed" role="navigation" aria-label="分页">
      <PaginationControls
        :current="currentPage"
        :page-size="pageSize"
        :total="total"
        @update:current="handlePageChange"
        @update:page-size="handleSizeChange"
        @change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>

    <!-- 添加/编辑对话框 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogType === 'add' ? '添加敏感词' : '编辑敏感词'"
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="formData" :rules="formRules" label-width="80px">
        <el-form-item label="敏感词" prop="word">
          <el-input v-model="formData.word" placeholder="请输入敏感词" maxlength="50" />
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-select v-model="formData.category" placeholder="请选择分类" clearable style="width: 100%">
            <el-option label="广告" value="advertisement" />
            <el-option label="色情" value="adult" />
            <el-option label="暴力" value="violence" />
            <el-option label="赌博" value="gambling" />
            <el-option label="毒品" value="drug" />
            <el-option label="诈骗" value="fraud" />
            <el-option label="政治" value="political" />
            <el-option label="其他" value="other" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="formData.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit" :loading="loading">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { sensitiveWordsApi, type SensitiveWord } from '@/api/sensitiveWords'
import PaginationControls from '../components/PaginationControls.vue'

// 搜索表单
const searchForm = reactive({
  status: null as number | null,
  keyword: ''
})

// 状态
const loading = ref(false)
const words = ref<SensitiveWord[]>([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)
const selectedIds = ref<number[]>([])

// 表格最大高度（视口高度减去头部、搜索栏、操作栏和分页的高度）
const tableMaxHeight = computed(() => {
  return window.innerHeight - 380
})

// 模态框
const dialogVisible = ref(false)
const dialogType = ref<'add' | 'edit'>('add')
const editingWord = ref<SensitiveWord | null>(null)
const formRef = ref<FormInstance>()

// 表单数据
const formData = reactive({
  word: '',
  category: '',
  status: 1
})

// 表单验证规则
const formRules: FormRules = {
  word: [
    { required: true, message: '请输入敏感词', trigger: 'blur' }
  ]
}

// 计算属性
const hasSelected = computed(() => selectedIds.value.length > 0)

// 获取敏感词列表
const fetchWords = async () => {
  loading.value = true
  try {
    const res = await sensitiveWordsApi.getSensitiveWords(
      currentPage.value - 1,
      pageSize.value,
      searchForm.status ?? undefined,
      searchForm.keyword || undefined
    )
    if (res.code === 200) {
      words.value = res.data || []
      total.value = res.total || 0
    } else {
      ElMessage.error(res.message || '获取失败')
    }
  } catch (error) {
    console.error('获取敏感词列表失败:', error)
    ElMessage.error('获取列表失败')
  } finally {
    loading.value = false
  }
}

// 搜索
const handleSearch = () => {
  currentPage.value = 1
  fetchWords()
}

// 重置
const handleReset = () => {
  searchForm.status = null
  searchForm.keyword = ''
  currentPage.value = 1
  fetchWords()
}

// 分页变化
const handlePageChange = (page: number) => {
  currentPage.value = page
  fetchWords()
}

// 每页数量变化
const handleSizeChange = (size: number) => {
  pageSize.value = size
  currentPage.value = 1
  fetchWords()
}

// 打开添加对话框
const openAddDialog = () => {
  dialogType.value = 'add'
  formData.word = ''
  formData.category = ''
  formData.status = 1
  editingWord.value = null
  dialogVisible.value = true
}

// 打开编辑对话框
const openEditDialog = (row: SensitiveWord) => {
  dialogType.value = 'edit'
  formData.word = row.word
  formData.category = row.category || ''
  formData.status = row.status || 1
  editingWord.value = row
  dialogVisible.value = true
}

// 提交表单
const handleSubmit = async () => {
  if (!formRef.value) return
  
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    
    loading.value = true
    try {
      let res
      if (dialogType.value === 'add') {
        res = await sensitiveWordsApi.createSensitiveWord({
          word: formData.word.trim(),
          category: formData.category || undefined,
          status: formData.status
        })
      } else {
        if (!editingWord.value?.id) return
        res = await sensitiveWordsApi.updateSensitiveWord(editingWord.value.id, {
          word: formData.word.trim(),
          category: formData.category || undefined,
          status: formData.status
        })
      }
      
      if (res.code === 200) {
        ElMessage.success(dialogType.value === 'add' ? '添加成功' : '更新成功')
        dialogVisible.value = false
        fetchWords()
      } else {
        ElMessage.error(res.message || '操作失败')
      }
    } catch (error) {
      console.error('操作失败:', error)
      ElMessage.error('操作失败')
    } finally {
      loading.value = false
    }
  })
}

// 删除敏感词
const handleDelete = async (row: SensitiveWord) => {
  if (!row.id) return
  
  try {
    await ElMessageBox.confirm('确定要删除该敏感词吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
    
    const res = await sensitiveWordsApi.deleteSensitiveWord(row.id)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      fetchWords()
    } else {
      ElMessage.error(res.message || '删除失败')
    }
  } catch (error) {
    if (error !== 'cancel') {
      console.error('删除失败:', error)
      ElMessage.error('删除失败')
    }
  }
}

// 批量删除
const handleBatchDelete = async () => {
  if (!selectedIds.value.length) return
  
  try {
    await ElMessageBox.confirm(`确定要删除选中的 ${selectedIds.value.length} 个敏感词吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
    
    const res = await sensitiveWordsApi.batchDeleteSensitiveWords(selectedIds.value)
    if (res.code === 200) {
      ElMessage.success('批量删除成功')
      selectedIds.value = []
      fetchWords()
    } else {
      ElMessage.error(res.message || '删除失败')
    }
  } catch (error) {
    if (error !== 'cancel') {
      console.error('批量删除失败:', error)
      ElMessage.error('删除失败')
    }
  }
}

// 选择变化
const handleSelectionChange = (selection: SensitiveWord[]) => {
  selectedIds.value = selection.map(item => item.id!)
}

// 格式化日期
const formatDate = (date: string | undefined) => {
  if (!date) return '-'
  return date.replace('T', ' ').substring(0, 19)
}

// 初始化
onMounted(() => {
  fetchWords()
})
</script>

<style scoped>
.sensitive-words-container {
  padding: 20px;
}

.search-card {
  margin-bottom: 20px;
}

.search-form {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.table-card .card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.text-gray {
  color: #999;
}

.sensitive-words-container {
  position: relative;
}

.table-wrapper {
  margin-bottom: 20px;
  width: 100%;
}

.content-main {
  flex: 1 1 auto;
  overflow: auto;
  padding-bottom: 92px;
}

.pagination-fixed {
  position: fixed;
  bottom: 12px;
  left: 240px;
  right: 0;
  display: flex;
  justify-content: center;
  align-items: center;
  pointer-events: auto;
  z-index: 900;
  padding: 6px 12px;
  box-sizing: border-box;
  width: calc(100vw - 240px);
  max-width: none;
}

/* 侧边栏收起时的分页定位调整 */
.ant-layout-has-sider .ant-layout-sider-collapsed ~ .ant-layout .pagination-fixed {
  left: 80px;
  width: calc(100vw - 80px);
}

.pagination-fixed .el-pagination {
  margin: 0 auto;
  display: inline-flex;
}
</style>
