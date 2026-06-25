<template>
  <div class="video-audit-detail">
    <!-- 视频预览 -->
    <div class="video-preview">
      <div class="preview-container" :class="{ 'is-expanded': isExpanded }">
        <video
          v-if="videoUrl"
          :src="videoUrl"
          controls
          class="video-player"
          :style="videoStyle"
        ></video>
        <div v-else class="video-placeholder">
          <span>🎬</span>
          <p>暂无视频预览</p>
        </div>
        <!-- 放大按钮 -->
        <button 
          v-if="videoUrl" 
          class="expand-btn" 
          @click="toggleExpand"
          :title="isExpanded ? '缩小' : '放大'"
        >
          {{ isExpanded ? '⛶ 缩小' : '⛶ 放大' }}
        </button>
      </div>
      <!-- 封面预览 -->
      <div v-if="coverUrl && !videoUrl" class="cover-preview">
        <img :src="coverUrl" alt="视频封面" />
      </div>
    </div>

    <!-- 放大查看模态框 -->
    <Teleport to="body">
      <div v-if="showModal" class="video-modal" @click="closeModal">
        <div class="modal-content" @click.stop>
          <button class="modal-close" @click="closeModal">&times;</button>
          <video
            :src="videoUrl"
            controls
            class="modal-video"
            autoplay
          ></video>
        </div>
      </div>
    </Teleport>

    <!-- 视频信息 -->
    <div class="video-info-section">
      <h3 class="section-title">视频信息</h3>
      <div class="info-grid">
        <div class="info-item">
          <span class="info-label">视频ID</span>
          <span class="info-value">{{ audit?.videoId }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">用户ID</span>
          <span class="info-value">{{ audit?.userId }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">视频标题</span>
          <span class="info-value">{{ videoInfo?.title || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">视频描述</span>
          <span class="info-value">{{ videoInfo?.description || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">视频时长</span>
          <span class="info-value">{{ formatDuration(videoInfo?.duration || 0) }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">视频格式</span>
          <span class="info-value">{{ videoInfo?.format || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">分辨率</span>
          <span class="info-value">{{ videoInfo?.width }}x{{ videoInfo?.height }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">文件大小</span>
          <span class="info-value">{{ formatFileSize(videoInfo?.size || 0) }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">视频标签</span>
          <span class="info-value">{{ formatTags(videoInfo?.tags) }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">上传时间</span>
          <span class="info-value">{{ formatDateTime(videoInfo?.createTime) }}</span>
        </div>
      </div>
    </div>

    <!-- 用户信息 -->
    <div class="user-info-section">
      <h3 class="section-title">用户信息</h3>
      <div v-if="userLoading" class="loading">加载中...</div>
      <div v-else-if="userInfo" class="info-grid">
        <div class="info-item">
          <span class="info-label">用户ID</span>
          <span class="info-value">{{ userInfo.id || userInfo.userId || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">用户名</span>
          <span class="info-value">{{ userInfo.username || userInfo.nickname || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">昵称</span>
          <span class="info-value">{{ userInfo.nickname || userInfo.username || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">邮箱</span>
          <span class="info-value">{{ userInfo.email || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">手机号</span>
          <span class="info-value">{{ userInfo.phone || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">用户状态</span>
          <span class="info-value">
            <span class="status-badge" :class="userInfo.status === 1 ? 'status-1' : 'status-2'">
              {{ userInfo.status === 1 ? '正常' : '禁用' }}
            </span>
          </span>
        </div>
        <div class="info-item">
          <span class="info-label">注册时间</span>
          <span class="info-value">{{ formatDateTime(userInfo.created_at || userInfo.createdAt || userInfo.createTime) }}</span>
        </div>
      </div>
      <div v-else class="no-data">暂无用户信息</div>
    </div>

    <!-- 审核状态 -->
    <div class="audit-section">
      <h3 class="section-title audit-title">审核状态</h3>
      <div class="info-grid">
        <div class="info-item">
          <span class="info-label">当前状态</span>
          <span class="info-value">
            <span class="status-badge" :class="`status-${audit?.auditStatus}`">
              {{ getAuditStatusText(audit?.auditStatus) }}
            </span>
          </span>
        </div>
        <div class="info-item">
          <span class="info-label">审核时间</span>
          <span class="info-value">{{ formatDateTime(audit?.auditTime) }}</span>
        </div>
        <div class="info-item" v-if="audit?.auditReason">
          <span class="info-label">拒绝原因</span>
          <span class="info-value reason-text">{{ audit.auditReason }}</span>
        </div>
      </div>
    </div>

    <!-- 统计数据 -->
    <div class="stats-section">
      <h3 class="section-title">视频数据</h3>
      <div class="stats-grid">
        <div class="stat-item">
          <span class="stat-value">{{ videoInfo?.viewCount || 0 }}</span>
          <span class="stat-label">播放量</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">{{ videoInfo?.likeCount || 0 }}</span>
          <span class="stat-label">点赞数</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">{{ videoInfo?.commentCount || 0 }}</span>
          <span class="stat-label">评论数</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">{{ videoInfo?.shareCount || 0 }}</span>
          <span class="stat-label">分享数</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { videoAuditApi, type VideoAudit, type VideoInfo } from '../api/videoAudit'

interface Props {
  audit: VideoAudit | null
}

const props = defineProps<Props>()

const emit = defineEmits<{
  refresh: []
}>()

const videoInfo = ref<VideoInfo | null>(null)
const userInfo = ref<any>(null)
const videoUrl = ref('')
const isExpanded = ref(false)
const showModal = ref(false)
const userLoading = ref(false)

// 计算封面URL：优先使用数据库封面，否则使用OSS第一帧
const coverUrl = computed(() => {
  if (videoInfo.value?.cover) {
    return videoInfo.value.cover
  }
  // 如果没有封面，使用OSS视频截图功能生成第一帧
  if (videoInfo.value?.videoUrl) {
    const url = videoInfo.value.videoUrl
    if (url.includes('oss-cn-') || url.includes('aliyuncs.com')) {
      const separator = url.includes('?') ? '&' : '?'
      return `${url}${separator}x-oss-process=video/snapshot,t_0,f_jpg`
    }
  }
  return ''
})

// 计算视频样式，保持16:9比例
const videoStyle = computed(() => {
  if (isExpanded.value) {
    return {
      maxWidth: '100%',
      maxHeight: '70vh'
    }
  }
  return {
    maxWidth: '320px',
    maxHeight: '180px'
  }
})

// 切换放大/缩小
const toggleExpand = () => {
  isExpanded.value = !isExpanded.value
}

// 打开模态框
const openModal = () => {
  if (videoUrl.value) {
    showModal.value = true
    // 阻止背景滚动
    document.body.style.overflow = 'hidden'
  }
}

// 关闭模态框
const closeModal = () => {
  showModal.value = false
  document.body.style.overflow = ''
}

// 加载视频详情
const loadVideoDetail = async () => {
  if (!props.audit) return

  try {
    const response = await videoAuditApi.getVideoDetail(props.audit.videoId)
    // 后端返回格式: { code, message, data }
    if (response && response.code === 200 && response.data) {
      videoInfo.value = response.data
      videoUrl.value = response.data.videoUrl || ''
    }
  } catch (error) {
    console.error('加载视频详情失败:', error)
  }
}

// 加载用户信息
const loadUserDetail = async () => {
  if (!props.audit?.userId) return

  userLoading.value = true
  try {
    const response = await videoAuditApi.getUserDetail(props.audit.userId)
    // 后端返回格式可能直接是用户对象
    if (response) {
      userInfo.value = response
    }
  } catch (error) {
    console.error('加载用户信息失败:', error)
  } finally {
    userLoading.value = false
  }
}

// 工具函数
const formatDuration = (seconds: number): string => {
  const mins = Math.floor(seconds / 60)
  const secs = seconds % 60
  return `${mins}:${secs.toString().padStart(2, '0')}`
}

const formatFileSize = (bytes: number): string => {
  if (bytes === 0) return '0 B'
  const k = 1024
  const sizes = ['B', 'KB', 'MB', 'GB']
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i]
}

const formatTags = (tags?: string): string => {
  if (!tags) return '-'
  try {
    const tagArray = typeof tags === 'string' ? JSON.parse(tags) : tags
    return Array.isArray(tagArray) ? tagArray.join(', ') : tags
  } catch {
    return tags
  }
}

const formatDateTime = (dateString?: string): string => {
  if (!dateString) return '-'
  const date = new Date(dateString)
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit'
  })
}

const getAuditStatusText = (status?: number): string => {
  const statusMap: Record<number, string> = {
    0: '待审核',
    1: '审核通过',
    2: '审核拒绝'
  }
  return statusMap[status || 0] || '待审核'
}

// 生命周期
onMounted(() => {
  loadVideoDetail()
  loadUserDetail()
})
</script>

<style scoped>
.video-audit-detail {
  padding: 20px;
  max-height: 70vh;
  overflow-y: auto;
}

/* 视频预览 */
.video-preview {
  margin-bottom: 24px;
}

.preview-container {
  position: relative;
  width: 320px;
  height: 180px;
  margin: 0 auto;
  background: #000;
  border-radius: 8px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.3s ease;
}

.preview-container.is-expanded {
  width: 100%;
  max-width: 600px;
  height: auto;
  aspect-ratio: 16 / 9;
}

.video-player {
  max-width: 320px;
  max-height: 180px;
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.preview-container.is-expanded .video-player {
  max-width: 100%;
  max-height: 70vh;
}

/* 放大按钮 */
.expand-btn {
  position: absolute;
  bottom: 8px;
  right: 8px;
  padding: 4px 10px;
  background: rgba(0, 0, 0, 0.6);
  color: #fff;
  border: none;
  border-radius: 4px;
  font-size: 12px;
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.2s ease;
}

.preview-container:hover .expand-btn {
  opacity: 1;
}

.expand-btn:hover {
  background: rgba(0, 0, 0, 0.8);
}

/* 封面预览 */
.cover-preview {
  width: 320px;
  height: 180px;
  margin: 0 auto;
  border-radius: 8px;
  overflow: hidden;
  background: #000;
}

.cover-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.video-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  background: #1a1a1a;
  color: #666;
}

.video-placeholder span {
  font-size: 48px;
  margin-bottom: 12px;
}

/* 视频模态框 */
.video-modal {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.9);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 9999;
  padding: 20px;
}

.modal-content {
  position: relative;
  max-width: 90vw;
  max-height: 90vh;
}

.modal-video {
  max-width: 100%;
  max-height: 90vh;
  border-radius: 8px;
}

.modal-close {
  position: absolute;
  top: -40px;
  right: 0;
  background: none;
  border: none;
  color: #fff;
  font-size: 32px;
  cursor: pointer;
  padding: 0;
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.modal-close:hover {
  color: #f00;
}

/* 信息区块 */
.section-title {
  font-size: 16px;
  font-weight: 600;
  color: #212529;
  margin: 0 0 16px 0;
  padding-bottom: 8px;
  border-bottom: 1px solid #e9ecef;
}

.audit-title {
  margin-top: 12px;
}

.video-info-section,
.audit-section,
.stats-section {
  margin-bottom: 24px;
}

/* 信息网格 */
.info-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
}

.info-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.info-label {
  font-size: 12px;
  color: #6c757d;
  font-weight: 500;
}

.info-value {
  font-size: 14px;
  color: #212529;
  word-break: break-all;
}

.reason-text {
  color: #dc3545;
  background: #ffebee;
  padding: 8px 12px;
  border-radius: 4px;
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

/* 统计网格 */
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 16px;
  background: #f8f9fa;
  border-radius: 8px;
}

.stat-value {
  font-size: 24px;
  font-weight: 600;
  color: #212529;
}

.stat-label {
  font-size: 12px;
  color: #6c757d;
  margin-top: 4px;
}

/* 响应式 */
@media (max-width: 768px) {
  .info-grid {
    grid-template-columns: 1fr;
  }

  .stats-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
