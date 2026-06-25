<template>
  <div class="video-management-page">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1 class="page-title">视频管理</h1>
      <p class="page-description">管理平台所有视频内容，支持编辑、下架、恢复等操作</p>
    </div>

    <!-- 筛选栏 -->
    <div class="filter-bar">
      <div class="filter-group">
        <div class="filter-item">
          <label for="keyword-input" class="filter-label">关键词:</label>
          <input
            id="keyword-input"
            v-model="filters.keyword"
            type="text"
            class="filter-input"
            placeholder="搜索标题、描述"
            @keyup.enter="handleSearch"
          />
        </div>

        <div class="filter-item">
          <label for="status-select" class="filter-label">视频状态:</label>
          <select
            id="status-select"
            v-model="filters.status"
            class="filter-select"
            @change="handleSearch"
          >
            <option value="">全部状态</option>
            <option value="0">上传中</option>
            <option value="1">处理中</option>
            <option value="2">已完成</option>
            <option value="3">处理失败</option>
            <option value="4">已删除</option>
            <option value="5">已下架</option>
          </select>
        </div>

        <div class="filter-item">
          <label for="audit-status-select" class="filter-label">审核状态:</label>
          <select
            id="audit-status-select"
            v-model="filters.auditStatus"
            class="filter-select"
            @change="handleSearch"
          >
            <option value="">全部</option>
            <option value="0">待审核</option>
            <option value="1">审核中</option>
            <option value="2">通过</option>
            <option value="3">拒绝</option>
          </select>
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
          <button type="button" class="btn btn-primary" @click="handleSearch">
            搜索
          </button>
          <button type="button" class="btn btn-secondary" @click="handleReset">
            重置
          </button>
        </div>
      </div>
    </div>

    <!-- 主内容 -->
    <div class="content-main">
      <div class="content-wrapper">
        <!-- 加载状态 -->
        <div v-if="loading" class="loading-state">
          <div class="spinner"></div>
          <p>加载中...</p>
        </div>

        <!-- 无数据状态 -->
        <div v-else-if="!videos || videos.length === 0" class="empty-state">
          <div class="empty-icon">🎬</div>
          <h3 class="empty-title">暂无视频数据</h3>
          <p class="empty-description">当前没有符合条件的视频</p>
        </div>

        <!-- 数据表格 -->
        <div v-else class="table-container">
          <div class="table-scroll-container" :style="{ maxHeight: tableMaxHeight + 'px' }">
            <table class="video-table" role="table" aria-label="视频管理列表">
              <caption class="sr-only">视频管理列表</caption>
              <thead>
                <tr role="row">
                  <th scope="col" class="col-video">视频信息</th>
                  <th scope="col" class="col-user">用户ID</th>
                  <th scope="col" class="col-stats">播放/点赞/评论</th>
                  <th scope="col" class="col-status">视频状态</th>
                  <th scope="col" class="col-audit">审核状态</th>
                  <th scope="col" class="col-date">创建时间</th>
                  <th scope="col" class="col-actions">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="video in videos" :key="video.id" role="row" class="table-row">
                  <td class="col-video">
                    <div class="video-info">
                      <div class="video-cover">
                        <img
                          v-if="getVideoCover(video)"
                          :src="getVideoCover(video)"
                          alt="视频封面"
                        />
                        <div v-else class="cover-placeholder">
                          <span>🎬</span>
                        </div>
                      </div>
                      <div class="video-details">
                        <div class="video-title" :title="video.title">
                          {{ video.title || `视频 #${video.id}` }}
                        </div>
                        <div class="video-id">ID: {{ video.id }}</div>
                        <div v-if="video.description" class="video-desc" :title="video.description">
                          {{ truncateText(video.description, 30) }}
                        </div>
                      </div>
                    </div>
                  </td>
                  <td class="col-user">{{ video.userId }}</td>
                  <td class="col-stats">
                    {{ formatCount(video.viewCount) }} / {{ formatCount(video.likeCount) }} / {{ formatCount(video.commentCount) }}
                  </td>
                  <td class="col-status">
                    <span class="status-badge" :class="`status-${video.status}`">
                      {{ getStatusText(video.status) }}
                    </span>
                    <div v-if="video.status === 5 && video.auditReason" class="audit-reason" :title="video.auditReason">
                      原因: {{ truncateText(video.auditReason, 20) }}
                    </div>
                  </td>
                  <td class="col-audit">
                    <span class="audit-badge" :class="`audit-${video.auditStatus}`">
                      {{ getAuditStatusText(video.auditStatus) }}
                    </span>
                  </td>
                  <td class="col-date">{{ formatDateTime(video.createdAt) }}</td>
                  <td class="col-actions">
                    <div class="action-buttons">
                      <button
                        type="button"
                        class="btn btn-sm btn-outline"
                        @click="handleView(video)"
                        aria-label="查看详情"
                      >
                        查看
                      </button>
                      <button
                        type="button"
                        class="btn btn-sm btn-edit"
                        @click="handleEdit(video)"
                        aria-label="编辑"
                      >
                        编辑
                      </button>
                      <button
                        v-if="video.status !== 4 && video.status !== 5"
                        type="button"
                        class="btn btn-sm btn-warning"
                        @click="handleTakeDown(video)"
                        aria-label="下架"
                      >
                        下架
                      </button>
                      <button
                        v-if="video.status === 5"
                        type="button"
                        class="btn btn-sm btn-success"
                        @click="handleRestore(video)"
                        aria-label="恢复上架"
                      >
                        恢复
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>

    <!-- 分页 -->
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

    <!-- 详情模态框 -->
    <Modal
      v-model:visible="detailVisible"
      title="视频详情"
      :width="800"
      height="80vh"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="closeDetail"
    >
      <div v-if="selectedVideo" class="video-detail">
        <!-- 视频播放器 -->
        <div class="detail-player">
          <video
            v-if="selectedVideo.videoUrl"
            :src="selectedVideo.videoUrl"
            controls
            controlsList="nodownload"
            class="video-player"
          >
            您的浏览器不支持 video 标签
          </video>
          <div v-else class="cover-large">
            <img v-if="getVideoCover(selectedVideo)" :src="getVideoCover(selectedVideo)" alt="封面" />
            <div v-else class="cover-placeholder">🎬</div>
          </div>
        </div>
        <!-- 视频信息 -->
        <div class="detail-info">
          <div class="detail-row">
            <span class="detail-label">视频ID:</span>
            <span class="detail-value">{{ selectedVideo.id }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">用户ID:</span>
            <span class="detail-value">{{ selectedVideo.userId }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">标题:</span>
            <span class="detail-value">{{ selectedVideo.title || '-' }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">描述:</span>
            <span class="detail-value">{{ selectedVideo.description || '-' }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">视频状态:</span>
            <span class="status-badge" :class="`status-${selectedVideo.status}`">
              {{ getStatusText(selectedVideo.status) }}
            </span>
          </div>
          <div class="detail-row">
            <span class="detail-label">审核状态:</span>
            <span class="audit-badge" :class="`audit-${selectedVideo.auditStatus}`">
              {{ getAuditStatusText(selectedVideo.auditStatus) }}
            </span>
          </div>
          <div v-if="selectedVideo.auditReason" class="detail-row">
            <span class="detail-label">审核原因:</span>
            <span class="detail-value">{{ selectedVideo.auditReason }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">播放量:</span>
            <span class="detail-value">{{ formatCount(selectedVideo.viewCount) }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">点赞量:</span>
            <span class="detail-value">{{ formatCount(selectedVideo.likeCount) }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">评论量:</span>
            <span class="detail-value">{{ formatCount(selectedVideo.commentCount) }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">分享量:</span>
            <span class="detail-value">{{ formatCount(selectedVideo.shareCount) }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">创建时间:</span>
            <span class="detail-value">{{ formatDateTime(selectedVideo.createdAt) }}</span>
          </div>
        </div>
      </div>
    </Modal>

    <!-- 编辑模态框 -->
    <Modal
      v-model:visible="editVisible"
      title="编辑视频信息"
      :width="500"
      :ok-loading="saving"
      @ok="confirmEdit"
      @cancel="cancelEdit"
    >
      <div class="edit-form">
        <div class="form-group">
          <label class="form-label">标题 <span class="required">*</span></label>
          <input
            v-model="editForm.title"
            type="text"
            class="form-input"
            placeholder="请输入视频标题"
            maxlength="100"
          />
        </div>
        <div class="form-group">
          <label class="form-label">描述</label>
          <textarea
            v-model="editForm.description"
            class="form-textarea"
            placeholder="请输入视频描述"
            rows="4"
            maxlength="500"
          ></textarea>
        </div>
      </div>
    </Modal>

    <!-- 下架模态框 -->
    <Modal
      v-model:visible="takeDownVisible"
      title="下架视频"
      :ok-loading="processing"
      :width="400"
      @ok="confirmTakeDown"
      @cancel="cancelTakeDown"
    >
      <div class="take-down-form">
        <div class="form-group">
          <label class="form-label">下架原因 <span class="required">*</span></label>
          <textarea
            v-model="takeDownReason"
            class="form-textarea"
            placeholder="请输入下架原因..."
            rows="3"
            maxlength="500"
          ></textarea>
        </div>
      </div>
    </Modal>

    <!-- 恢复上架确认 -->
    <Modal
      v-model:visible="restoreVisible"
      title="恢复上架"
      :ok-loading="processing"
      :width="400"
      @ok="confirmRestore"
      @cancel="cancelRestore"
    >
      <div class="restore-form">
        <p class="confirm-text">确定要恢复上架该视频吗？</p>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { message } from 'ant-design-vue'
import { useAuthStore } from '../stores/auth'
import { videosApi, type Video } from '../api/videos'
import PaginationControls from '../components/PaginationControls.vue'
import Modal from '../components/Modal.vue'

// 类型定义
interface Filters {
  keyword?: string
  status?: string
  auditStatus?: string
  startDate?: string
  endDate?: string
}

interface PaginationState {
  current: number
  size: number
  total: number
}

interface EditForm {
  id?: number
  title?: string
  description?: string
}

// 响应式数据
const authStore = useAuthStore()
const loading = ref(false)
const saving = ref(false)
const processing = ref(false)
const videos = ref<Video[]>([])
const detailVisible = ref(false)
const selectedVideo = ref<Video | null>(null)
const editVisible = ref(false)
const editForm = reactive<EditForm>({})
const takeDownVisible = ref(false)
const takeDownReason = ref('')
const videoToTakeDown = ref<Video | null>(null)
const restoreVisible = ref(false)
const videoToRestore = ref<Video | null>(null)

// 筛选条件
const filters = reactive<Filters>({
  keyword: '',
  status: '',
  auditStatus: '',
  startDate: '',
  endDate: ''
})

// 分页状态
const pagination = reactive<PaginationState>({
  current: 1,
  size: 10,
  total: 0
})

// 表格最大高度
const tableMaxHeight = computed(() => {
  return window.innerHeight - 380
})

// 加载视频列表
const loadVideos = async () => {
  loading.value = true
  try {
    const params = {
      page: pagination.current - 1,
      size: pagination.size,
      keyword: filters.keyword || undefined,
      status: filters.status ? parseInt(filters.status) : undefined,
      auditStatus: filters.auditStatus ? parseInt(filters.auditStatus) : undefined,
      startDate: filters.startDate || undefined,
      endDate: filters.endDate || undefined
    }

    const response: any = await videosApi.getList(params)
    videos.value = response.data || []
    pagination.total = response.total || 0
  } catch (error: any) {
    console.error('加载视频列表失败:', error)
    message.error('加载视频列表失败: ' + (error.response?.data?.message || error.message))
  } finally {
    loading.value = false
  }
}

const handleSearch = () => {
  pagination.current = 1
  loadVideos()
}

const handlePageChange = (page: number) => {
  pagination.current = page
  loadVideos()
}

const handlePageSizeChange = (size: number) => {
  pagination.size = size
  pagination.current = 1
  loadVideos()
}

const handleReset = () => {
  filters.keyword = ''
  filters.status = ''
  filters.auditStatus = ''
  filters.startDate = ''
  filters.endDate = ''
  pagination.current = 1
  loadVideos()
}

// 工具函数
const getVideoCover = (video: Video): string => {
  if (video.cover) {
    return video.cover
  }
  if (video.videoUrl) {
    const videoUrl = video.videoUrl
    if (videoUrl.includes('oss-cn-') || videoUrl.includes('aliyuncs.com')) {
      const separator = videoUrl.includes('?') ? '&' : '?'
      return `${videoUrl}${separator}x-oss-process=video/snapshot,t_0,f_jpg`
    }
  }
  return ''
}

const getStatusText = (status?: number): string => {
  const statusMap: Record<number, string> = {
    0: '上传中',
    1: '处理中',
    2: '已完成',
    3: '处理失败',
    4: '已删除',
    5: '已下架'
  }
  return statusMap[status || 0] || '未知'
}

const getAuditStatusText = (status?: number): string => {
  const statusMap: Record<number, string> = {
    0: '待审核',
    1: '审核中',
    2: '通过',
    3: '拒绝'
  }
  return statusMap[status || 0] || '未知'
}

const formatCount = (count?: number): string => {
  if (!count) return '0'
  if (count >= 100000000) {
    return (count / 100000000).toFixed(1) + '亿'
  }
  if (count >= 10000) {
    return (count / 10000).toFixed(1) + '万'
  }
  return count.toString()
}

const formatDateTime = (dateString?: string) => {
  if (!dateString) return '-'
  const date = new Date(dateString)
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

const truncateText = (text: string, maxLength: number): string => {
  if (!text) return ''
  if (text.length <= maxLength) return text
  return text.substring(0, maxLength) + '...'
}

// 操作处理
const handleView = (video: Video) => {
  selectedVideo.value = video
  detailVisible.value = true
}

const closeDetail = () => {
  detailVisible.value = false
  selectedVideo.value = null
}

const handleEdit = (video: Video) => {
  editForm.id = video.id
  editForm.title = video.title || ''
  editForm.description = video.description || ''
  editVisible.value = true
}

const confirmEdit = async () => {
  if (!editForm.title?.trim()) {
    message.error('请输入视频标题')
    return
  }

  saving.value = true
  try {
    await videosApi.update(editForm.id!, {
      title: editForm.title.trim(),
      description: editForm.description?.trim()
    })
    message.success('更新成功')
    editVisible.value = false
    loadVideos()
  } catch (error: any) {
    console.error('更新失败:', error)
    message.error('更新失败: ' + (error.response?.data?.message || error.message))
  } finally {
    saving.value = false
  }
}

const cancelEdit = () => {
  editVisible.value = false
  Object.assign(editForm, { id: undefined, title: '', description: '' })
}

const handleTakeDown = (video: Video) => {
  videoToTakeDown.value = video
  takeDownReason.value = ''
  takeDownVisible.value = true
}

const confirmTakeDown = async () => {
  if (!takeDownReason.value.trim()) {
    message.error('请输入下架原因')
    return
  }

  if (!videoToTakeDown.value) return

  processing.value = true
  try {
    const operatorId = authStore.user?.id
    await videosApi.takeDown(videoToTakeDown.value.id, {
      operatorId,
      reason: takeDownReason.value.trim()
    })
    message.success('下架成功')
    takeDownVisible.value = false
    loadVideos()
  } catch (error: any) {
    console.error('下架失败:', error)
    message.error('下架失败: ' + (error.response?.data?.message || error.message))
  } finally {
    processing.value = false
  }
}

const cancelTakeDown = () => {
  takeDownVisible.value = false
  videoToTakeDown.value = null
  takeDownReason.value = ''
}

const handleRestore = (video: Video) => {
  videoToRestore.value = video
  restoreVisible.value = true
}

const confirmRestore = async () => {
  if (!videoToRestore.value) return

  processing.value = true
  try {
    const operatorId = authStore.user?.id
    await videosApi.restore(videoToRestore.value.id, { operatorId })
    message.success('恢复上架成功')
    restoreVisible.value = false
    loadVideos()
  } catch (error: any) {
    console.error('恢复上架失败:', error)
    message.error('恢复上架失败: ' + (error.response?.data?.message || error.message))
  } finally {
    processing.value = false
  }
}

const cancelRestore = () => {
  restoreVisible.value = false
  videoToRestore.value = null
}

// 生命周期
onMounted(() => {
  loadVideos()
})
</script>

<style scoped>
.video-management-page {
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

/* 筛选栏样式 */
.filter-bar {
  background: #fff;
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

.filter-actions {
  display: flex;
  gap: 8px;
}

/* 按钮样式 */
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

/* 主内容区域 */
.content-main {
  flex: 1 1 auto;
  overflow: visible;
  padding-bottom: 92px;
}

.content-wrapper {
  max-width: none;
  margin: 0 auto;
  width: 100%;
  position: relative;
  padding-left: 12px;
  padding-right: 12px;
  box-sizing: border-box;
}

/* 加载和无数据状态 */
.loading-state,
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 60px 20px;
  text-align: center;
  background: white;
  border-radius: 8px;
}

.spinner {
  width: 40px;
  height: 40px;
  border: 4px solid #f3f3f3;
  border-top: 4px solid #007bff;
  border-radius: 50%;
  animation: spin 1s linear infinite;
  margin-bottom: 16px;
}

@keyframes spin {
  0% { transform: rotate(0deg); }
  100% { transform: rotate(360deg); }
}

.empty-icon {
  font-size: 48px;
  margin-bottom: 16px;
}

.empty-title {
  font-size: 18px;
  font-weight: 600;
  color: #495057;
  margin: 0 0 8px 0;
}

.empty-description {
  font-size: 14px;
  color: #6c757d;
  margin: 0;
}

/* 表格样式 */
.table-container {
  overflow-x: auto;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  background: white;
}

.table-scroll-container {
  overflow-y: auto;
  overflow-x: auto;
}

.video-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.video-table th,
.video-table td {
  padding: 12px 16px;
  text-align: left;
  border-bottom: 1px solid #e9ecef;
}

.video-table th {
  background: #f8f9fa;
  font-weight: 600;
  color: #495057;
  white-space: nowrap;
  position: sticky;
  top: 0;
  z-index: 1;
}

.video-table tbody tr:hover {
  background: #f8f9fa;
}

.table-row:last-child td {
  border-bottom: none;
}

/* 列宽设置 */
.col-video { width: 300px; }
.col-user { width: 80px; }
.col-stats { width: 120px; }
.col-status { width: 90px; }
.col-audit { width: 100px; }
.col-date { width: 150px; }
.col-actions { width: 180px; }

/* 视频信息 */
.video-info {
  display: flex;
  align-items: center;
  gap: 12px;
}

.video-cover {
  width: 60px;
  height: 80px;
  border-radius: 4px;
  overflow: hidden;
  background: #f0f0f0;
  flex-shrink: 0;
}

.video-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cover-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #e9ecef;
  color: #6c757d;
  font-size: 20px;
}

.video-details {
  min-width: 0;
}

.video-title {
  font-weight: 500;
  color: #212529;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 200px;
}

.video-id {
  font-size: 12px;
  color: #6c757d;
  margin-top: 4px;
}

.video-desc {
  font-size: 12px;
  color: #6c757d;
  margin-top: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 200px;
}

/* 统计信息 */
.stats-item {
  font-size: 12px;
  color: #495057;
  line-height: 1.6;
}

/* 状态徽章 */
.status-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 12px;
  font-weight: 500;
}

.audit-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 12px;
  font-weight: 500;
}

.audit-reason {
  font-size: 11px;
  color: #6c757d;
  margin-top: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100px;
}

/* 状态颜色 */
.status-0 { background: #fff3e0; color: #f57c00; }
.status-1 { background: #e3f2fd; color: #1976d2; }
.status-2 { background: #e8f5e8; color: #388e3c; }
.status-3 { background: #ffebee; color: #d32f2f; }
.status-4 { background: #ffebee; color: #9e1040; }
.status-5 { background: #f3e5f5; color: #7b1fa2; }

.audit-0 { background: #fff3e0; color: #f57c00; }
.audit-1 { background: #e3f2fd; color: #1976d2; }
.audit-2 { background: #e8f5e8; color: #388e3c; }
.audit-3 { background: #ffebee; color: #d32f2f; }

/* 操作按钮 */
.action-buttons {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.btn-sm {
  padding: 4px 8px;
  font-size: 12px;
}

.btn-outline {
  background: transparent;
  color: #007bff;
  border: 1px solid #007bff;
}

.btn-outline:hover {
  background: #007bff;
  color: white;
}

.btn-edit {
  background: #17a2b8;
  color: white;
  border: 1px solid #17a2b8;
}

.btn-edit:hover {
  background: #138496;
  border-color: #11706b;
}

.btn-warning {
  background: #ffc107;
  color: #212529;
  border: 1px solid #ffc107;
}

.btn-warning:hover {
  background: #e0a800;
  border-color: #d39e00;
}

.btn-success {
  background: #28a745;
  color: white;
  border: 1px solid #28a745;
}

.btn-success:hover {
  background: #218838;
  border-color: #1e7e34;
}

/* 分页 */
.pagination-fixed {
  position: fixed;
  bottom: 12px;
  left: 240px;
  right: 0;
  display: flex;
  justify-content: center;
  align-items: center;
  z-index: 900;
  padding: 6px 12px;
  box-sizing: border-box;
  width: calc(100vw - 240px);
  max-width: none;
}

/* 详情模态框 */
.video-detail {
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding: 10px;
}

.detail-player {
  width: 100%;
  background: #000;
  border-radius: 8px;
  overflow: hidden;
}

.video-player {
  width: 100%;
  max-height: 400px;
  display: block;
}

.cover-large {
  width: 100%;
  height: 300px;
  border-radius: 8px;
  overflow: hidden;
  background: #f0f0f0;
}

.cover-large img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.detail-cover {
  width: 200px;
  height: 280px;
  border-radius: 8px;
  overflow: hidden;
  background: #f0f0f0;
  flex-shrink: 0;
}

.detail-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.detail-info {
  flex: 1;
  overflow-y: auto;
}

.detail-row {
  display: flex;
  padding: 8px 0;
  border-bottom: 1px solid #e9ecef;
}

.detail-row:last-child {
  border-bottom: none;
}

.detail-label {
  width: 100px;
  font-weight: 500;
  color: #495057;
  flex-shrink: 0;
}

.detail-value {
  flex: 1;
  color: #212529;
  word-break: break-all;
}

/* 表单样式 */
.edit-form,
.take-down-form,
.restore-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.form-label {
  font-size: 14px;
  font-weight: 500;
  color: #374151;
}

.required {
  color: #ef4444;
}

.form-input {
  padding: 8px 12px;
  border: 1px solid #d1d5db;
  border-radius: 4px;
  font-size: 14px;
}

.form-input:focus {
  outline: none;
  border-color: #3b82f6;
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.1);
}

.form-textarea {
  padding: 8px 12px;
  border: 1px solid #d1d5db;
  border-radius: 4px;
  font-size: 14px;
  font-family: inherit;
  resize: vertical;
  min-height: 80px;
}

.form-textarea:focus {
  outline: none;
  border-color: #3b82f6;
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.1);
}

.confirm-text {
  font-size: 14px;
  color: #495057;
  margin: 0;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

/* 响应式设计 */
@media (max-width: 1024px) {
  .col-stats,
  .col-audit {
    display: none;
  }
}

@media (max-width: 768px) {
  .filter-group {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-item {
    width: 100%;
  }

  .filter-select,
  .filter-input {
    width: 100%;
  }

  .filter-actions {
    justify-content: center;
  }

  .video-management-page {
    padding: 16px;
  }

  .page-title {
    font-size: 20px;
  }

  .video-table {
    font-size: 12px;
  }

  .video-table th,
  .video-table td {
    padding: 8px 12px;
  }

  .col-date,
  .col-user {
    display: none;
  }

  .action-buttons {
    flex-direction: column;
    gap: 4px;
  }
}
</style>
