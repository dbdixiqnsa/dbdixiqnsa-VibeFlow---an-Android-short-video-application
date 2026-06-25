<template>
  <div class="video-audit-list">
    <!-- 加载状态 -->
    <div v-if="loading" class="loading-state">
      <div class="spinner"></div>
      <p>加载中...</p>
    </div>

    <!-- 无数据状态 -->
    <div v-else-if="!audits || audits.length === 0" class="empty-state">
      <div class="empty-icon">🎬</div>
      <h3 class="empty-title">暂无待审核视频</h3>
      <p class="empty-description">当前没有待审核的视频数据</p>
    </div>

    <!-- 数据表格 -->
    <div v-else class="table-container">
      <!-- 批量操作栏 -->
      <div class="batch-toolbar">
        <el-checkbox
          v-model="allSelected"
          :indeterminate="isIndeterminate"
          @change="handleSelectAll"
        >
          全选
        </el-checkbox>
        <button
          v-if="selectedIds.length > 0"
          type="button"
          class="btn btn-primary btn-sm"
          @click="handleBatchClick"
        >
          批量审核 ({{ selectedIds.length }})
        </button>
      </div>

      <!-- 表格滚动容器 -->
      <div class="table-scroll-container" :style="{ maxHeight: tableMaxHeight + 'px' }">
        <table class="audit-table" role="table" aria-label="视频审核列表">
        <caption class="sr-only">视频审核列表</caption>
        <thead>
          <tr role="row">
            <th scope="col" class="col-checkbox"></th>
            <th scope="col" class="col-video">视频信息</th>
            <th scope="col" class="col-user">用户ID</th>
            <th scope="col" class="col-duration">时长</th>
            <th scope="col" class="col-status">审核状态</th>
            <th scope="col" class="col-date">上传时间</th>
            <th scope="col" class="col-actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="audit in audits"
            :key="audit.id"
            role="row"
            class="table-row"
          >
            <td class="col-checkbox">
              <el-checkbox
                v-model="selectedIds"
                :label="audit.videoId"
                :value="audit.videoId"
              />
            </td>
            <td class="col-video">
              <div class="video-info">
                <div class="video-cover">
                  <img
                    v-if="getVideoCover(audit)"
                    :src="getVideoCover(audit)"
                    alt="视频封面"
                  />
                  <div v-else class="cover-placeholder">
                    <span>🎬</span>
                  </div>
                </div>
                <div class="video-details">
                  <div class="video-title">{{ getVideoTitle(audit) }}</div>
                  <div class="video-id">ID: {{ audit.videoId }}</div>
                </div>
              </div>
            </td>
            <td class="col-user">{{ audit.userId }}</td>
            <td class="col-duration">{{ getVideoDuration(audit) }}</td>
            <td class="col-status">
              <span class="status-badge" :class="`status-${audit.auditStatus}`">
                {{ getAuditStatusText(audit.auditStatus) }}
              </span>
            </td>
            <td class="col-date">{{ formatDateTime(audit.createTime) }}</td>
            <td class="col-actions">
              <div class="action-buttons">
                <button
                  type="button"
                  class="btn btn-sm btn-outline"
                  @click="handleView(audit)"
                  aria-label="查看详情"
                >
                  查看
                </button>
                <button
                  v-if="canAudit && audit.auditStatus === 0"
                  type="button"
                  class="btn btn-sm btn-success"
                  @click="handleApprove(audit)"
                  aria-label="通过审核"
                >
                  通过
                </button>
                <button
                  v-if="canAudit && audit.auditStatus === 0"
                  type="button"
                  class="btn btn-sm btn-danger"
                  @click="handleReject(audit)"
                  aria-label="拒绝审核"
                >
                  拒绝
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
      </div>
    </div>

    <!-- 插槽：表格底部区域（用于放置分页） -->
    <div class="table-footer-slot" aria-hidden="false">
      <slot name="pagination"></slot>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import type { VideoAudit } from '../api/videoAudit'

interface Props {
  audits: VideoAudit[]
  loading: boolean
  canAudit: boolean
}

const props = defineProps<Props>()

// 表格最大高度（视口高度减去头部、筛选栏、操作栏和分页的高度）
const tableMaxHeight = computed(() => {
  return window.innerHeight - 380
})

const emit = defineEmits<{
  view: [audit: VideoAudit]
  approve: [audit: VideoAudit]
  reject: [audit: VideoAudit]
  'batch-audit': [ids: number[]]
}>()

// 选择状态
const selectedIds = ref<number[]>([])

// 全选状态
const allSelected = ref(false)
const isIndeterminate = computed(() => {
  return selectedIds.value.length > 0 &&
         selectedIds.value.length < props.audits.length
})

// 处理全选
const handleSelectAll = (checked: boolean) => {
  if (checked) {
    selectedIds.value = props.audits.map(a => a.videoId)
  } else {
    selectedIds.value = []
  }
}

// 处理批量点击
const handleBatchClick = () => {
  emit('batch-audit', selectedIds.value)
}

// 工具函数
const getVideoTitle = (audit: VideoAudit): string => {
  // 优先使用视频标题，否则使用默认格式
  return audit.title || `视频 #${audit.videoId}`
}

const getVideoCover = (audit: VideoAudit): string => {
  // 优先使用数据库中存储的封面
  if (audit.cover) {
    return audit.cover
  }
  
  // 如果没有封面，使用OSS视频截图功能生成第一帧
  if (audit.videoUrl) {
    const videoUrl = audit.videoUrl
    // 检查是否是阿里云OSS的视频URL
    if (videoUrl.includes('oss-cn-') || videoUrl.includes('aliyuncs.com')) {
      // 添加截图参数，从第0秒提取一帧
      const separator = videoUrl.includes('?') ? '&' : '?'
      return `${videoUrl}${separator}x-oss-process=video/snapshot,t_0,f_jpg`
    }
  }
  
  return ''
}

const getVideoDuration = (audit: VideoAudit): string => {
  // 格式化视频时长
  const duration = audit.duration || 0
  const mins = Math.floor(duration / 60)
  const secs = duration % 60
  return `${mins}:${secs.toString().padStart(2, '0')}`
}

const getAuditStatusText = (status?: number): string => {
  const statusMap: Record<number, string> = {
    0: '待审核',
    1: '审核通过',
    2: '审核拒绝'
  }
  return statusMap[status || 0] || '待审核'
}

const formatDuration = (seconds: number): string => {
  const mins = Math.floor(seconds / 60)
  const secs = seconds % 60
  return `${mins}:${secs.toString().padStart(2, '0')}`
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

// 事件处理
const handleView = (audit: VideoAudit) => {
  emit('view', audit)
}

const handleApprove = (audit: VideoAudit) => {
  emit('approve', audit)
}

const handleReject = (audit: VideoAudit) => {
  emit('reject', audit)
}
</script>

<style scoped>
.video-audit-list {
  width: 100%;
}

.loading-state,
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 60px 20px;
  text-align: center;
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

/* 批量工具栏 */
.batch-toolbar {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px 16px;
  background: #f8f9fa;
  border-bottom: 1px solid #e9ecef;
}

.table-container {
  overflow-x: auto;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  background: white;
  display: flex;
  flex-direction: column;
}

.table-scroll-container {
  overflow-y: auto;
  overflow-x: auto;
}

.audit-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.audit-table th,
.audit-table td {
  padding: 12px 16px;
  text-align: left;
  border-bottom: 1px solid #e9ecef;
}

.audit-table th {
  background: #f8f9fa;
  font-weight: 600;
  color: #495057;
  white-space: nowrap;
}

.audit-table tbody tr:hover {
  background: #f8f9fa;
}

.table-row:last-child td {
  border-bottom: none;
}

/* 列宽设置 */
.col-checkbox { width: 40px; }
.col-video { width: 280px; }
.col-user { width: 100px; }
.col-duration { width: 80px; }
.col-status { width: 100px; }
.col-date { width: 160px; }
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
  max-width: 180px;
}

.video-id {
  font-size: 12px;
  color: #6c757d;
  margin-top: 4px;
}

/* 状态徽章 */
.status-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 12px;
  font-weight: 500;
}

.status-0 { background: #fff3e0; color: #f57c00; }
.status-1 { background: #e8f5e8; color: #388e3c; }
.status-2 { background: #ffebee; color: #d32f2f; }

/* 操作按钮 */
.action-buttons {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.btn {
  padding: 4px 8px;
  border: 1px solid transparent;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  text-decoration: none;
  display: inline-block;
}

.btn-sm {
  padding: 2px 6px;
  font-size: 11px;
}

.btn-outline {
  background: transparent;
  color: #007bff;
  border-color: #007bff;
}

.btn-outline:hover {
  background: #007bff;
  color: white;
}

.btn-success {
  background: #28a745;
  color: white;
  border-color: #28a745;
}

.btn-success:hover {
  background: #218838;
  border-color: #1e7e34;
}

.btn-danger {
  background: #dc3545;
  color: white;
  border-color: #dc3545;
}

.btn-danger:hover {
  background: #c82333;
  border-color: #bd2130;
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

/* 屏幕阅读器辅助 */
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
  .col-video {
    width: 220px;
  }
}

@media (max-width: 768px) {
  .audit-table {
    font-size: 12px;
  }

  .audit-table th,
  .audit-table td {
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

  .btn {
    width: 100%;
    text-align: center;
  }
}

.table-footer-slot {
  margin-top: 16px;
  display: flex;
  justify-content: center;
  align-items: center;
  width: 100%;
  padding: 12px;
  box-sizing: border-box;
  background: transparent;
}
</style>
