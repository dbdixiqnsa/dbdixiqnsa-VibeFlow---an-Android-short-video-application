<template>
  <div class="video-tags-container">
    <!-- 搜索栏 -->
    <el-card class="search-card">
      <el-form :inline="true" :model="searchForm" class="search-form">
        <el-form-item label="标签分类">
          <el-select v-model="searchForm.category" placeholder="全部分类" clearable style="width: 150px">
            <el-option label="时尚" value="fashion" />
            <el-option label="美食" value="food" />
            <el-option label="音乐" value="music" />
            <el-option label="舞蹈" value="dance" />
            <el-option label="游戏" value="game" />
            <el-option label="科技" value="tech" />
            <el-option label="运动" value="sports" />
            <el-option label="旅行" value="travel" />
            <el-option label="宠物" value="pet" />
            <el-option label="搞笑" value="humor" />
            <el-option label="娱乐" value="entertainment" />
            <el-option label="剧情" value="drama" />
            <el-option label="知识" value="knowledge" />
            <el-option label="生活" value="life" />
            <el-option label="育儿" value="parenting" />
            <el-option label="健康" value="health" />
            <el-option label="动漫" value="anime" />
            <el-option label="汽车" value="car" />
            <el-option label="理财" value="finance" />
            <el-option label="其它" value="other" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="searchForm.keyword" placeholder="标签名称" clearable style="width: 200px" />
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
          :data="tags"
          :max-height="tableMaxHeight"
          @selection-change="handleSelectionChange"
          stripe
          border
          fit
          style="width: 100%"
        >
          <el-table-column type="selection" width="60" :resizable="false" align="center" />
          <el-table-column prop="id" label="ID" min-width="80" align="center" />
          <el-table-column prop="tagName" label="标签名称" min-width="120" show-overflow-tooltip />
          <el-table-column prop="tagCategory" label="分类" min-width="100" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.tagCategory" size="small">{{ getCategoryLabel(row.tagCategory) }}</el-tag>
              <span v-else class="text-gray">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="usageCount" label="使用次数" min-width="100" align="center">
            <template #default="{ row }">
              {{ row.usageCount || 0 }}
            </template>
          </el-table-column>
          <el-table-column prop="hotLevel" label="热度" min-width="140" align="center">
            <template #default="{ row }">
              <el-rate v-model="row.hotLevel" :disabled="true" :max="5" show-text :texts="['冷门', '一般', '较热', '热门', '爆火']" />
            </template>
          </el-table-column>
          <el-table-column prop="isSystem" label="系统标签" min-width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.isSystem === 1 ? 'success' : 'info'" size="small">
                {{ row.isSystem === 1 ? '是' : '否' }}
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
      :title="dialogType === 'add' ? '添加视频标签' : '编辑视频标签'"
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="formData" :rules="formRules" label-width="100px">
        <el-form-item label="标签名称" prop="tagName">
          <el-input v-model="formData.tagName" placeholder="请输入标签名称" maxlength="50" />
        </el-form-item>
        <el-form-item label="分类" prop="tagCategory">
          <el-select v-model="formData.tagCategory" placeholder="请选择分类" clearable style="width: 100%">
            <el-option label="时尚" value="fashion" />
            <el-option label="美食" value="food" />
            <el-option label="音乐" value="music" />
            <el-option label="舞蹈" value="dance" />
            <el-option label="游戏" value="game" />
            <el-option label="科技" value="tech" />
            <el-option label="运动" value="sports" />
            <el-option label="旅行" value="travel" />
            <el-option label="宠物" value="pet" />
            <el-option label="搞笑" value="humor" />
            <el-option label="娱乐" value="entertainment" />
            <el-option label="剧情" value="drama" />
            <el-option label="知识" value="knowledge" />
            <el-option label="生活" value="life" />
            <el-option label="育儿" value="parenting" />
            <el-option label="健康" value="health" />
            <el-option label="动漫" value="anime" />
            <el-option label="汽车" value="car" />
            <el-option label="理财" value="finance" />
            <el-option label="其它" value="other" />
          </el-select>
        </el-form-item>
        <el-form-item label="热度等级" prop="hotLevel">
          <el-rate v-model="formData.hotLevel" :max="5" show-score />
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
import { videoTagsApi, type VideoTag } from '@/api/videoTags'
import PaginationControls from '../components/PaginationControls.vue'

// 分类映射
const categoryMap: Record<string, string> = {
  fashion: '时尚',
  food: '美食',
  music: '音乐',
  dance: '舞蹈',
  game: '游戏',
  tech: '科技',
  sports: '运动',
  travel: '旅行',
  pet: '宠物',
  humor: '搞笑',
  entertainment: '娱乐',
  drama: '剧情',
  knowledge: '知识',
  life: '生活',
  parenting: '育儿',
  health: '健康',
  anime: '动漫',
  car: '汽车',
  finance: '理财',
  other: '其它'
}

const getCategoryLabel = (category: string) => {
  return categoryMap[category] || category
}

// 搜索表单
const searchForm = reactive({
  category: '',
  keyword: ''
})

// 状态
const loading = ref(false)
const tags = ref<VideoTag[]>([])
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
const editingTag = ref<VideoTag | null>(null)
const formRef = ref<FormInstance>()

// 表单数据
const formData = reactive({
  tagName: '',
  tagCategory: '',
  hotLevel: 0
})

// 表单验证规则
const formRules: FormRules = {
  tagName: [
    { required: true, message: '请输入标签名称', trigger: 'blur' }
  ]
}

// 计算属性
const hasSelected = computed(() => selectedIds.value.length > 0)

// 获取视频标签列表
const fetchTags = async () => {
  loading.value = true
  try {
    const res = await videoTagsApi.getVideoTags(
      currentPage.value - 1,
      pageSize.value,
      searchForm.category || undefined,
      searchForm.keyword || undefined
    )
    if (res.code === 200) {
      tags.value = res.data || []
      total.value = res.total || 0
    } else {
      ElMessage.error(res.message || '获取失败')
    }
  } catch (error) {
    console.error('获取视频标签列表失败:', error)
    ElMessage.error('获取列表失败')
  } finally {
    loading.value = false
  }
}

// 搜索
const handleSearch = () => {
  currentPage.value = 1
  fetchTags()
}

// 重置
const handleReset = () => {
  searchForm.category = ''
  searchForm.keyword = ''
  currentPage.value = 1
  fetchTags()
}

// 分页变化
const handlePageChange = (page: number) => {
  currentPage.value = page
  fetchTags()
}

// 每页数量变化
const handleSizeChange = (size: number) => {
  pageSize.value = size
  currentPage.value = 1
  fetchTags()
}

// 打开添加对话框
const openAddDialog = () => {
  dialogType.value = 'add'
  formData.tagName = ''
  formData.tagCategory = ''
  formData.hotLevel = 0
  editingTag.value = null
  dialogVisible.value = true
}

// 打开编辑对话框
const openEditDialog = (row: VideoTag) => {
  dialogType.value = 'edit'
  formData.tagName = row.tagName
  formData.tagCategory = row.tagCategory || ''
  formData.hotLevel = row.hotLevel || 0
  editingTag.value = row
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
        res = await videoTagsApi.createVideoTag({
          tagName: formData.tagName.trim(),
          tagCategory: formData.tagCategory || undefined,
          hotLevel: formData.hotLevel
        })
      } else {
        if (!editingTag.value?.id) return
        res = await videoTagsApi.updateVideoTag(editingTag.value.id, {
          tagName: formData.tagName.trim(),
          tagCategory: formData.tagCategory || undefined,
          hotLevel: formData.hotLevel
        })
      }

      if (res.code === 200) {
        ElMessage.success(dialogType.value === 'add' ? '添加成功' : '更新成功')
        dialogVisible.value = false
        fetchTags()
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

// 删除标签
const handleDelete = async (row: VideoTag) => {
  if (!row.id) return

  try {
    await ElMessageBox.confirm('确定要删除该标签吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })

    const res = await videoTagsApi.deleteVideoTag(row.id)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      fetchTags()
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
    await ElMessageBox.confirm(`确定要删除选中的 ${selectedIds.value.length} 个标签吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })

    const res = await videoTagsApi.batchDeleteVideoTags(selectedIds.value)
    if (res.code === 200) {
      ElMessage.success('批量删除成功')
      selectedIds.value = []
      fetchTags()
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
const handleSelectionChange = (selection: VideoTag[]) => {
  selectedIds.value = selection.map(item => item.id!)
}

// 格式化日期
const formatDate = (date: string | undefined) => {
  if (!date) return '-'
  return date.replace('T', ' ').substring(0, 19)
}

// 初始化
onMounted(() => {
  fetchTags()
})
</script>

<style scoped>
.video-tags-container {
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

.video-tags-container {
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
