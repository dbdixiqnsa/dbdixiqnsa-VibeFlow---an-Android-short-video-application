<template>
  <div class="video-audit-page">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1 class="page-title">视频审核管理</h1>
      <p class="page-description">管理用户上传视频的审核流程</p>
    </div>

    <!-- 筛选栏 -->
    <div class="filter-bar">
      <div class="filter-group">
        <div class="filter-item">
          <label for="status-select" class="filter-label">审核状态:</label>
          <select
            id="status-select"
            v-model="filters.status"
            class="filter-select"
            @change="handleSearch"
          >
            <option value="">全部状态</option>
            <option value="0">待审核</option>
            <option value="1">审核通过</option>
            <option value="2">审核拒绝</option>
          </select>
        </div>

        <div class="filter-item search-item">
          <label for="keyword-input" class="filter-label">关键词:</label>
          <input
            id="keyword-input"
            v-model="filters.keyword"
            type="text"
            class="filter-input"
            placeholder="搜索视频ID、标题等"
            @keyup.enter="handleSearch"
          />
        </div>

        <div class="filter-item">
          <label for="start-date" class="filter-label">开始时间:</label>
          <input
            id="start-date"
            v-model="filters.startDate"
            type="datetime-local"
            class="filter-input"
            @change="handleSearch"
          />
        </div>

        <div class="filter-item">
          <label for="end-date" class="filter-label">结束时间:</label>
          <input
            id="end-date"
            v-model="filters.endDate"
            type="datetime-local"
            class="filter-input"
            @change="handleSearch"
          />
        </div>

        <div class="filter-actions">
          <button
            type="button"
            class="btn btn-primary"
            @click="handleSearch"
          >
            搜索
          </button>
          <button
            type="button"
            class="btn btn-secondary"
            @click="handleReset"
          >
            重置
          </button>
        </div>
      </div>
    </div>

    <!-- 主内容：列表 -->
    <div class="content-main">
      <div class="content-wrapper">
        <VideoAuditList
          :audits="audits"
          :loading="loading"
          :can-audit="canAudit"
          @view="handleViewDetail"
          @approve="handleApproveClick"
          @reject="handleRejectClick"
          @batch-audit="handleBatchAudit"
        >
          <template #pagination>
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
        </VideoAuditList>
      </div>
    </div>

    <!-- 详情模态框 -->
    <Modal
      v-model:visible="detailVisible"
      title="视频审核详情"
      :width="900"
      height="80vh"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="closeDetail"
    >
      <VideoAuditDetail
        v-if="detailVisible && selectedAudit"
        :audit="selectedAudit"
        @refresh="loadAudits"
      />
    </Modal>

    <!-- 拒绝审核模态框 -->
    <Modal
      v-model:visible="rejectModalVisible"
      title="拒绝审核"
      :ok-loading="rejecting"
      :width="380"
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
          placeholder="请输入拒绝审核的原因..."
          rows="4"
          maxlength="500"
        ></textarea>
        <div class="form-hint">
          还可以输入 {{ 500 - rejectReason.length }} 个字符
        </div>
      </div>
    </Modal>

    <!-- 批量审核模态框 -->
    <Modal
      v-model:visible="batchModalVisible"
      title="批量审核"
      :ok-loading="batchProcessing"
      @ok="confirmBatchAudit"
      @cancel="cancelBatchAudit"
    >
      <div class="batch-form">
        <div class="batch-info">
          已选择 <span class="batch-count">{{ selectedVideoIds.length }}</span> 个视频
        </div>
        <div class="batch-action">
          <label class="form-label">审核操作</label>
          <div class="action-buttons">
            <button
              type="button"
              class="btn btn-success"
              :class="{ active: batchAction === 1 }"
              @click="batchAction = 1"
            >
              全部通过
            </button>
            <button
              type="button"
              class="btn btn-danger"
              :class="{ active: batchAction === 2 }"
              @click="batchAction = 2"
            >
              全部拒绝
            </button>
          </div>
        </div>
        <div v-if="batchAction === 2" class="batch-reason">
          <label for="batch-reason" class="form-label">
            拒绝原因 <span class="required">*</span>
          </label>
          <textarea
            id="batch-reason"
            v-model="batchReason"
            class="form-textarea"
            placeholder="请输入批量拒绝的原因..."
            rows="3"
            maxlength="500"
          ></textarea>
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
  videoAuditApi,
  type VideoAudit,
  type VideoAuditPage
} from '../api/videoAudit'
import VideoAuditList from '../components/VideoAuditList.vue'
import PaginationControls from '../components/PaginationControls.vue'
import Modal from '../components/Modal.vue'
import VideoAuditDetail from '../components/VideoAuditDetail.vue'

// 类型定义
interface Filters {
  status?: string
  keyword?: string
  startDate?: string
  endDate?: string
}

interface PaginationState {
  current: number
  size: number
  total: number
}

// 响应式数据
const authStore = useAuthStore()
const loading = ref(false)
const audits = ref<VideoAudit[]>([])
const detailVisible = ref(false)
const selectedAudit = ref<VideoAudit | null>(null)
const rejectModalVisible = ref(false)
const rejectReason = ref('')
const rejecting = ref(false)
const auditToReject = ref<VideoAudit | null>(null)

// 批量审核相关
const batchModalVisible = ref(false)
const selectedVideoIds = ref<number[]>([])
const batchAction = ref<number>(1) // 1-通过，2-拒绝
const batchReason = ref('')
const batchProcessing = ref(false)

// 筛选条件
const filters = reactive<Filters>({
  status: '',
  keyword: '',
  startDate: '',
  endDate: ''
})

// 分页状态
const pagination = reactive<PaginationState>({
  current: 1,
  size: 10,
  total: 0
})

// 权限检查
const canAudit = computed(() => {
  return authStore.userPermissions?.includes('video.audit') ||
         authStore.userPermissions?.includes('video.approve') ||
         authStore.userPermissions?.includes('video.reject')
})

// 加载审核列表
const loadAudits = async () => {
  loading.value = true
  try {
    // 首先测试API连接
    const testResponse: any = await videoAuditApi.test()
    console.log('API Test:', testResponse)
    
    const params = {
      page: pagination.current - 1,
      size: pagination.size,
      status: filters.status || undefined,
      startDate: filters.startDate || undefined,
      endDate: filters.endDate || undefined
    }

    const response: any = await videoAuditApi.getAllAudits(
      params.page,
      params.size,
      params.status ? parseInt(params.status) : undefined,
      params.startDate,
      params.endDate
    )

    console.log('Audits Response:', response)
    
    // 后端返回格式: { code, message, data, total }
    // 需要转换为前端格式: { content, totalElements }
    audits.value = response.data || []
    pagination.total = response.total || 0
  } catch (error: any) {
    console.error('加载审核列表失败:', error)
    message.error('加载审核列表失败: ' + (error.response?.data?.message || error.message))
  } finally {
    loading.value = false
  }
}

const handleSearch = () => {
  pagination.current = 1
  loadAudits()
}

const handlePageChange = (page: number) => {
  pagination.current = page
  loadAudits()
}

const handlePageSizeChange = (size: number) => {
  pagination.size = size
  pagination.current = 1
  loadAudits()
}

const handleReset = () => {
  filters.status = ''
  filters.keyword = ''
  filters.startDate = ''
  filters.endDate = ''
  pagination.current = 1
  loadAudits()
}

const handleViewDetail = (record: VideoAudit) => {
  selectedAudit.value = record
  detailVisible.value = true
}

const handleApproveClick = (record: VideoAudit) => {
  handleApprove(record)
}

const handleApprove = async (record: VideoAudit) => {
  try {
    // 获取当前管理员ID
    const auditorId = authStore.user?.id
    await videoAuditApi.auditVideo(record.videoId, { 
      status: 1,
      auditorId 
    })
    message.success('审核通过成功')
    loadAudits()
  } catch (error) {
    console.error('审核通过失败:', error)
    message.error('审核通过失败')
  }
}

const handleRejectClick = (record: VideoAudit) => {
  auditToReject.value = record
  rejectReason.value = ''
  rejectModalVisible.value = true
}

const confirmReject = async () => {
  if (!rejectReason.value.trim()) {
    message.error('请输入拒绝原因')
    return
  }

  if (!auditToReject.value) return

  // 获取当前管理员ID
  const auditorId = authStore.user?.id
  
  rejecting.value = true
  try {
    await videoAuditApi.auditVideo(auditToReject.value.videoId, {
      status: 2,
      reason: rejectReason.value.trim(),
      auditorId
    })
    message.success('审核拒绝成功')
    rejectModalVisible.value = false
    loadAudits()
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
  auditToReject.value = null
}

// 批量审核处理
const handleBatchAudit = (selectedIds: number[]) => {
  selectedVideoIds.value = selectedIds
  batchAction.value = 1
  batchReason.value = ''
  batchModalVisible.value = true
}

const confirmBatchAudit = async () => {
  if (batchAction.value === 2 && !batchReason.value.trim()) {
    message.error('请输入批量拒绝原因')
    return
  }

  // 获取当前管理员ID
  const auditorId = authStore.user?.id
  
  batchProcessing.value = true
  try {
    await videoAuditApi.batchAudit(selectedVideoIds.value, {
      status: batchAction.value,
      reason: batchReason.value.trim() || undefined,
      auditorId
    })
    message.success(`批量${batchAction.value === 1 ? '通过' : '拒绝'}成功`)
    batchModalVisible.value = false
    loadAudits()
  } catch (error) {
    console.error('批量审核失败:', error)
    message.error('批量审核失败')
  } finally {
    batchProcessing.value = false
  }
}

const cancelBatchAudit = () => {
  batchModalVisible.value = false
  selectedVideoIds.value = []
  batchReason.value = ''
}

const closeDetail = () => {
  detailVisible.value = false
  selectedAudit.value = null
}

// 生命周期
onMounted(() => {
  loadAudits()
})
</script>

<style scoped>
.video-audit-page {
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
.reject-form,
.batch-form {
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

/* 批量审核样式 */
.batch-info {
  font-size: 14px;
  color: #495057;
  margin-bottom: 8px;
}

.batch-count {
  font-weight: 600;
  color: #3b82f6;
  font-size: 18px;
}

.batch-action {
  margin: 16px 0;
}

.action-buttons {
  display: flex;
  gap: 12px;
  margin-top: 8px;
}

.btn {
  padding: 8px 16px;
  border: 1px solid transparent;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  background: #f8f9fa;
  color: #495057;
}

.btn.active {
  color: white;
}

.btn-success {
  border-color: #28a745;
  color: #28a745;
}

.btn-success.active {
  background: #28a745;
  color: white;
}

.btn-success:hover {
  background: #28a745;
  color: white;
}

.btn-danger {
  border-color: #dc3545;
  color: #dc3545;
}

.btn-danger.active {
  background: #dc3545;
  color: white;
}

.btn-danger:hover {
  background: #dc3545;
  color: white;
}

.batch-reason {
  margin-top: 16px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .video-audit-page {
    padding: 16px;
  }

  .page-title {
    font-size: 20px;
  }
}

@media (max-width: 480px) {
  .video-audit-page {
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
.video-audit-page {
  position: relative;
}

.content-main {
  flex: 1 1 auto;
  overflow: visible;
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

/* 调整 el-pagination 在固定底部的显示 */
.pagination-fixed ::v-deep .el-pagination {
  margin: 0 auto;
  display: inline-flex;
}

/* 内容 wrapper */
.content-wrapper {
  max-width: none;
  margin: 0 auto;
  width: 100%;
  position: relative;
  padding-left: 12px;
  padding-right: 12px;
  box-sizing: border-box;
}

/* 筛选栏样式 */
.filter-bar {
  background: #f8f9fa;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 20px;
}

.filter-group {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  align-items: end;
}

.filter-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.filter-item.search-item {
  flex: 1;
  min-width: 200px;
}

.filter-label {
  font-size: 14px;
  font-weight: 500;
  color: #495057;
}

.filter-select,
.filter-input {
  padding: 8px 12px;
  border: 1px solid #ced4da;
  border-radius: 4px;
  font-size: 14px;
  color: #495057;
  background: white;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.filter-select:focus,
.filter-input:focus {
  outline: none;
  border-color: #007bff;
  box-shadow: 0 0 0 2px rgba(0, 123, 255, 0.25);
}

.filter-select {
  min-width: 120px;
}

.filter-input {
  width: 100%;
}

.filter-actions {
  display: flex;
  gap: 8px;
}

.btn {
  padding: 8px 16px;
  border: 1px solid transparent;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-primary {
  background: #007bff;
  color: white;
  border-color: #007bff;
}

.btn-primary:hover {
  background: #0056b3;
  border-color: #004085;
}

.btn-secondary {
  background: #6c757d;
  color: white;
  border-color: #6c757d;
}

.btn-secondary:hover {
  background: #545b62;
  border-color: #4e555b;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .filter-group {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-item.search-item {
    min-width: auto;
  }

  .filter-actions {
    justify-content: center;
  }
}
</style>
