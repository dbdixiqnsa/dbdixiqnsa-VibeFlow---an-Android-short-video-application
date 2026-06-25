<template>
  <div class="shop-applications-page">
    <!-- 页面标题 -->
    <div class="page-header">
      <p class="page-description">管理商家入驻申请的审核流程</p>
    </div>

    <!-- 筛选组件 -->
    <FilterBar
      :filters="filters"
      @update:filters="handleFiltersUpdate"
      @search="handleSearch"
      @reset="handleReset"
    />

    <!-- 主内容：列表（占据剩余高度） -->
    <div class="content-main">
      <div class="content-wrapper">
        <ApplicationList
          :applications="applications"
          :loading="loading"
          :can-approve="canApprove"
          @view="handleViewDetail"
          @approve="handleApproveClick"
          @reject="handleRejectClick"
        >
          <template #pagination>
            <!-- 分页固定在底部（与列表同级），由 modal 遮罩覆盖时会被遮挡 --> 
            <div class="pagination-fixed" role="navigation" aria-label="分页">
              <PaginationControls
                :current="pagination.current"
                :page-size="pagination.size"
                :total="pagination.total"
                @update:current="handlePageChange"
                @update:page-size="handlePageSizeChange"
                @change="handlePageChange"
                @size-change="handlePageSizeChange"
              />
            </div>
          </template>
        </ApplicationList>
      </div>
    </div>

    <!-- 详情模态框 -->
    <Modal
      v-model:visible="detailVisible"
      title="商家申请详情"
      :width="1100"
      height="80vh"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="closeDetail"
    >
      <ShopApplicationDetail
        v-if="detailVisible && selectedApplication"
        :application="selectedApplication"
        @refresh="loadApplications"
      />
    </Modal>

    <!-- 拒绝申请模态框 -->
    <Modal
      v-model:visible="rejectModalVisible"
      title="拒绝申请"
      :ok-loading="rejecting"
      @ok="confirmReject"
      @cancel="cancelReject"
    >
      <div class="reject-form">
        <label for="reject-reason" class="form-label">
          拒绝原因 <span class="required">*</span>
        </label>
        <textarea
          id="reject-reason"
          v-model="rejectReason"
          class="form-textarea"
          placeholder="请输入拒绝申请的原因..."
          rows="4"
          maxlength="500"
        ></textarea>
        <div class="form-hint">
          还可以输入 {{ 500 - rejectReason.length }} 个字符
        </div>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { message } from 'ant-design-vue'
import { useAuthStore } from '../stores/auth'
import {
  getShopApplications,
  ShopApplication,
  ShopApplicationPage,
  approveShopApplication,
  rejectShopApplication
} from '../api/shopApplications'
import FilterBar from '../components/FilterBar.vue'
import ApplicationList from '../components/ApplicationList.vue'
import PaginationControls from '../components/PaginationControls.vue'
import Modal from '../components/Modal.vue'
import ShopApplicationDetail from '../components/ShopApplicationDetail.vue'

// 类型定义
interface Filters {
  status?: string
  merchantType?: string
  keyword?: string
}

interface PaginationState {
  current: number
  size: number
  total: number
}

// 响应式数据
const authStore = useAuthStore()
const loading = ref(false)
const applications = ref<ShopApplication[]>([])
const detailVisible = ref(false)
const selectedApplication = ref<ShopApplication | null>(null)
const rejectModalVisible = ref(false)
const rejectReason = ref('')
const rejecting = ref(false)
const applicationToReject = ref<ShopApplication | null>(null)

// 筛选条件，默认显示“全部”
const filters = reactive<Filters>({
  status: '',
  merchantType: '',
  keyword: ''
})

// 分页状态
const pagination = reactive<PaginationState>({
  current: 1,
  size: 10,
  total: 0
})

// 权限检查
const canApprove = computed(() => {
  return authStore.userPermissions?.includes('merchant.approve') ||
         authStore.userPermissions?.includes('merchant.reject')
})

// 事件处理
const loadApplications = async () => {
  loading.value = true
  try {
    const params = {
      page: pagination.current - 1, // 后端分页从0开始
      size: pagination.size,
      ...filters
    }

    const response: ShopApplicationPage = await getShopApplications(
      params.page,
      params.size,
      params.status,
      params.merchantType,
      params.keyword
    )

    applications.value = response.content
    pagination.total = response.totalElements

    // 如果当前有正在查看的申请，更新它的数据
    if (selectedApplication.value) {
      const updatedApplication = applications.value.find(app => app.id === selectedApplication.value!.id)
      if (updatedApplication) {
        selectedApplication.value = updatedApplication
      }
    }
  } catch (error) {
    console.error('加载申请列表失败:', error)
    message.error('加载申请列表失败')
  } finally {
    loading.value = false
  }
}

const handleFiltersUpdate = (newFilters: Filters) => {
  Object.assign(filters, newFilters)
  pagination.current = 1
  loadApplications()
}

const handleSearch = () => {
  pagination.current = 1
  loadApplications()
}

const handlePageChange = (page: number) => {
  pagination.current = page
  loadApplications()
}

const handlePageSizeChange = (size: number) => {
  pagination.size = size
  pagination.current = 1
  loadApplications()
}

const handleReset = () => {
  // 重置为全部/空
  filters.status = ''
  filters.merchantType = ''
  filters.keyword = ''
  pagination.current = 1
  loadApplications()
}

const handleViewDetail = (record: ShopApplication) => {
  selectedApplication.value = record
  detailVisible.value = true
}

const handleApproveClick = (record: ShopApplication) => {
  // 这里可以添加确认对话框，或者直接调用 API
  handleApprove(record)
}

const handleApprove = async (record: ShopApplication) => {
  try {
    await approveShopApplication(record.id)
    message.success('审核通过成功')
    loadApplications()
  } catch (error) {
    console.error('审核通过失败:', error)
    message.error('审核通过失败')
  }
}

const handleRejectClick = (record: ShopApplication) => {
  applicationToReject.value = record
  rejectReason.value = ''
  rejectModalVisible.value = true
}

const confirmReject = async () => {
  if (!rejectReason.value.trim()) {
    message.error('请输入拒绝原因')
    return
  }

  if (!applicationToReject.value) return

  rejecting.value = true
  try {
    await rejectShopApplication(applicationToReject.value.id, { reason: rejectReason.value.trim() })
    message.success('审核拒绝成功')
    rejectModalVisible.value = false
    loadApplications()
  } catch (error) {
    console.error('审核拒绝失败:', error)
    message.error('审核拒绝失败')
  } finally {
    rejecting.value = false
  }
}

const cancelReject = () => {
  rejectModalVisible.value = false
  rejectReason.value = ''
  applicationToReject.value = null
}

const closeDetail = () => {
  detailVisible.value = false
  selectedApplication.value = null
}

// 生命周期
onMounted(() => {
  loadApplications()
})
</script>

<style scoped>
.shop-applications-page {
  min-height: calc(100vh - 112px);
  display: flex;
  flex-direction: column;
  padding: 20px;
  background: #f8f9fa;
}

.page-header {
  margin-bottom: 24px;
  text-align: left;
}

.page-title {
  font-size: 24px;
  font-weight: 600;
  color: #1f2937;
  margin: 0 0 8px 0;
}

.page-description {
  font-size: 14px;
  color: #6b7280;
  margin: 0;
}

/* 拒绝表单样式 */
.reject-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-label {
  font-size: 14px;
  font-weight: 500;
  color: #374151;
}

.required {
  color: #ef4444;
}

.form-textarea {
  padding: 8px 12px;
  border: 1px solid #d1d5db;
  border-radius: 4px;
  font-size: 14px;
  font-family: inherit;
  resize: vertical;
  min-height: 80px;
  transition: border-color 0.2s ease;
}

.form-textarea:focus {
  outline: none;
  border-color: #3b82f6;
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.1);
}

.form-hint {
  font-size: 12px;
  color: #6b7280;
  text-align: right;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .shop-applications-page {
    padding: 16px;
  }

  .page-title {
    font-size: 20px;
  }
}

@media (max-width: 480px) {
  .shop-applications-page {
    padding: 12px;
  }

  .page-header {
    margin-bottom: 16px;
  }

  .page-title {
    font-size: 18px;
  }

  .page-description {
    font-size: 13px;
  }
}

/* 固定底部分页相关样式 */
.shop-applications-page {
  position: relative;
}

.content-main {
  flex: 1 1 auto;
  overflow: auto;
  /* 给固定底部的分页留出空间，避免遮挡内容（footer 高度约 72px） */
  padding-bottom: 92px;
}

.pagination-fixed {
  position: fixed;
  bottom: 12px;
  /* 相对于内容区域定位：左侧从侧边栏右侧开始 */
  left: 240px;
  right: 0;
  display: flex;
  justify-content: center;
  align-items: center;
  pointer-events: auto;
  z-index: 900; /* 低于 Modal 遮罩层，确保被遮罩覆盖 */
  padding: 6px 12px;
  box-sizing: border-box;
  /* 分页组件宽度适应内容区域 */
  width: calc(100vw - 240px);
  max-width: none;
}

/* 当侧边栏收起时的分页定位调整 */
.ant-layout-has-sider .ant-layout-sider-collapsed ~ .ant-layout .pagination-fixed {
  left: 80px;
  width: calc(100vw - 80px);
}

.pagination-fixed > * {
  pointer-events: auto;
  width: 100%;
  max-width: none;
  display: flex;
  justify-content: center;
}

/* 调整 el-pagination 在固定底部的显示，使其居中且无额外 margin */
.pagination-fixed ::v-deep .el-pagination {
  margin: 0 auto;
  display: inline-flex;
}

/* 内容 wrapper，限制宽度并居中 */
.content-wrapper {
  /* 移除固定最大宽度以铺满可用水平空间 */
  max-width: none;
  margin: 0 auto;
  width: 100%;
  position: relative;
  padding-left: 12px;
  padding-right: 12px;
  box-sizing: border-box;
}
</style>