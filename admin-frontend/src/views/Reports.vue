<template>
  <div class="reports-page">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1 class="page-title">举报管理</h1>
      <p class="page-description">管理用户提交的举报内容</p>
    </div>

    <!-- 筛选栏 -->
    <div class="filter-bar">
      <div class="filter-group">
        <!-- 举报类型 -->
        <div class="filter-item">
          <label for="type-select" class="filter-label">举报类型:</label>
          <select
            id="type-select"
            v-model="filters.type"
            class="filter-select"
            @change="handleSearch"
          >
            <option :value="undefined">全部类型</option>
            <option :value="1">视频</option>
            <option :value="2">用户</option>
            <option :value="3">评论</option>
            <option :value="4">直播</option>
          </select>
        </div>

        <!-- 处理状态 -->
        <div class="filter-item">
          <label for="status-select" class="filter-label">状态:</label>
          <select
            id="status-select"
            v-model="filters.status"
            class="filter-select"
            @change="handleSearch"
          >
            <option :value="undefined">全部状态</option>
            <option :value="0">待处理</option>
            <option :value="1">已通过</option>
            <option :value="2">已驳回</option>
            <option :value="3">已处理</option>
          </select>
        </div>

        <!-- 举报原因 -->
        <div class="filter-item">
          <label for="reason-select" class="filter-label">举报原因:</label>
          <select
            id="reason-select"
            v-model="filters.reason"
            class="filter-select"
            @change="handleSearch"
          >
            <option :value="undefined">全部原因</option>
            <option :value="1">垃圾信息</option>
            <option :value="2">违法违规</option>
            <option :value="3">色情内容</option>
            <option :value="4">暴力内容</option>
            <option :value="5">其他</option>
          </select>
        </div>

        <!-- 关键词搜索 -->
        <div class="filter-item search-item">
          <label for="keyword-input" class="filter-label">关键词:</label>
          <input
            id="keyword-input"
            v-model="filters.keyword"
            type="text"
            class="filter-input"
            placeholder="搜索举报描述"
            @keyup.enter="handleSearch"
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

    <!-- 举报列表 -->
    <div class="content-main">
      <div class="content-wrapper">
        <div class="reports-table-wrapper">
          <div class="table-scroll-container" :style="{ maxHeight: tableMaxHeight + 'px' }">
            <table class="reports-table">
              <thead>
                <tr>
                  <th class="col-id">ID</th>
                  <th>举报类型</th>
                  <th>被举报内容</th>
                  <th>举报原因</th>
                  <th>状态</th>
                  <th>处罚措施</th>
                  <th>举报时间</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-if="loading">
                  <td colspan="8" class="loading-cell">
                    <div class="loading-spinner"></div>
                    加载中...
                  </td>
                </tr>
                <tr v-else-if="reports.length === 0">
                  <td colspan="8" class="empty-cell">
                    暂无举报数据
                  </td>
                </tr>
                <tr v-for="report in reports" :key="report.id">
                  <td>
                    <span class="report-id">{{ report.id }}</span>
                  </td>
                  <td>
                    <span
                      class="type-badge"
                      :class="getTypeClass(report.type)"
                    >
                      {{ report.typeName }}
                    </span>
                  </td>
                  <td class="target-cell">
                    <div v-if="report.type === 1" class="target-video">
                      <img
                        v-if="getCoverUrl(report)"
                        :src="getCoverUrl(report)"
                        :alt="report.targetTitle"
                        class="target-cover"
                        @error="handleImageError($event)"
                      />
                      <div v-else class="target-cover-placeholder">暂无</div>
                      <span class="target-title" :title="report.targetTitle">
                        {{ report.targetTitle || '视频 #' + report.targetId }}
                      </span>
                    </div>
                    <div v-else-if="report.type === 2" class="target-user">
                      <img
                        v-if="report.targetAvatar"
                        :src="report.targetAvatar"
                        :alt="report.targetNickname"
                        class="target-avatar"
                        @error="handleImageError($event)"
                      />
                      <div v-else class="target-avatar-placeholder">用户</div>
                      <span class="target-title" :title="report.targetNickname">
                        {{ report.targetNickname || report.targetUsername || '用户 #' + report.targetId }}
                      </span>
                    </div>
                    <span v-else class="target-title">
                      {{ getTargetDisplay(report) }}
                    </span>
                  </td>
                  <td>
                    <span
                      class="reason-badge"
                      :class="getReasonClass(report.reason)"
                    >
                      {{ report.reasonName }}
                    </span>
                  </td>
                  <td>
                    <span
                      class="status-badge"
                      :class="getStatusClass(report.status)"
                    >
                      {{ report.statusName }}
                    </span>
                  </td>
                  <td>
                    <span class="penalty-text">
                      {{ report.penaltyName || '-' }}
                    </span>
                  </td>
                  <td>{{ formatDate(report.createdAt) }}</td>
                  <td>
                    <div class="action-buttons">
                      <button
                        class="btn btn-sm btn-info"
                        @click="viewReportDetail(report)"
                      >
                        详情
                      </button>
                      <button
                        v-if="report.status === 0"
                        class="btn btn-sm btn-primary"
                        @click="openHandleModal(report)"
                      >
                        处理
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <!-- 分页组件 -->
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
      </div>
    </div>

    <!-- 举报详情模态框 -->
    <Modal
      v-model:visible="detailVisible"
      title="举报详情"
      :width="700"
      height="80vh"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="closeDetail"
    >
      <div v-if="selectedReport" class="report-detail">
        <!-- 举报信息 -->
        <div class="detail-section">
          <h3 class="section-title">举报信息</h3>
          <div class="detail-grid">
            <div class="detail-item">
              <span class="detail-label">举报ID:</span>
              <span class="detail-value">{{ selectedReport.id }}</span>
            </div>
            <div class="detail-item">
              <span class="detail-label">举报类型:</span>
              <span class="detail-value">{{ selectedReport.typeName }}</span>
            </div>
            <div class="detail-item">
              <span class="detail-label">举报原因:</span>
              <span class="detail-value reason-badge" :class="getReasonClass(selectedReport.reason)">
                {{ selectedReport.reasonName }}
              </span>
            </div>
            <div class="detail-item">
              <span class="detail-label">状态:</span>
              <span class="detail-value status-badge" :class="getStatusClass(selectedReport.status)">
                {{ selectedReport.statusName }}
              </span>
            </div>
            <div class="detail-item full-width">
              <span class="detail-label">详细描述:</span>
              <span class="detail-value">{{ selectedReport.description || '无' }}</span>
            </div>
            <div class="detail-item">
              <span class="detail-label">举报时间:</span>
              <span class="detail-value">{{ formatDateTime(selectedReport.createdAt) }}</span>
            </div>
          </div>
        </div>

        <!-- 被举报内容 -->
        <div v-if="selectedReport.target" class="detail-section">
          <h3 class="section-title">被举报内容</h3>
          <div v-if="selectedReport.type === 1" class="target-video-detail">
            <!-- 视频预览区域 -->
            <div class="video-preview-container">
              <div class="video-preview-wrapper">
                <!-- 视频播放器 -->
                <div v-if="detailVideoUrl" class="video-player-wrapper">
                  <video
                    :src="detailVideoUrl"
                    controls
                    class="detail-video-player"
                  ></video>
                </div>
                <!-- 如果没有视频URL但有封面，显示封面 -->
                <div v-else-if="getDetailCoverUrl(selectedReport)" class="cover-display">
                  <img
                    :src="getDetailCoverUrl(selectedReport)"
                    :alt="selectedReport.target.title"
                    class="detail-cover-image"
                    @error="handleImageError($event)"
                  />
                </div>
                <!-- 都没有则显示占位 -->
                <div v-else class="video-cover-placeholder">暂无视频</div>
              </div>
            </div>
            <div class="video-info">
              <div class="detail-item">
                <span class="detail-label">视频标题:</span>
                <span class="detail-value">{{ selectedReport.target.title || '无' }}</span>
              </div>
              <div class="detail-item">
                <span class="detail-label">视频描述:</span>
                <span class="detail-value">{{ selectedReport.target.description || '无' }}</span>
              </div>
              <div class="detail-item">
                <span class="detail-label">视频状态:</span>
                <span class="detail-value">{{ selectedReport.target.statusName || '未知' }}</span>
              </div>
              <div class="detail-item">
                <span class="detail-label">观看数:</span>
                <span class="detail-value">{{ selectedReport.target.viewCount || 0 }}</span>
              </div>
            </div>
          </div>
          <div v-else-if="selectedReport.type === 2" class="target-user-detail">
            <img
              v-if="selectedReport.target.avatar"
              :src="selectedReport.target.avatar"
              :alt="selectedReport.target.nickname"
              class="user-avatar-large"
              @error="handleImageError($event)"
            />
            <div v-else class="user-avatar-large-placeholder">用户</div>
            <div class="user-info">
              <div class="detail-item">
                <span class="detail-label">用户名:</span>
                <span class="detail-value">{{ selectedReport.target.username || '无' }}</span>
              </div>
              <div class="detail-item">
                <span class="detail-label">昵称:</span>
                <span class="detail-value">{{ selectedReport.target.nickname || '无' }}</span>
              </div>
              <div class="detail-item">
                <span class="detail-label">账户状态:</span>
                <span class="detail-value">{{ getUserStatusText(selectedReport.target.status) }}</span>
              </div>
            </div>
          </div>
        </div>

        <!-- 处理结果 -->
        <div v-if="selectedReport.status !== 0" class="detail-section">
          <h3 class="section-title">处理结果</h3>
          <div class="detail-grid">
            <div class="detail-item">
              <span class="detail-label">处罚措施:</span>
              <span class="detail-value">{{ selectedReport.penaltyName || '无' }}</span>
            </div>
            <div class="detail-item">
              <span class="detail-label">处理结果:</span>
              <span class="detail-value">{{ selectedReport.handleResult || '无' }}</span>
            </div>
          </div>
        </div>

        <!-- 操作按钮 -->
        <div v-if="selectedReport.status === 0" class="detail-actions">
          <button
            class="btn btn-primary"
            @click="openHandleModal(selectedReport)"
          >
            处理举报
          </button>
          <button
            v-if="selectedReport.type === 1 && selectedReport.target"
            class="btn btn-warning"
            @click="openVideoEditModal(selectedReport)"
          >
            编辑视频
          </button>
          <button
            v-if="selectedReport.type === 1 && selectedReport.target"
            class="btn"
            :class="selectedReport.target.status === 5 ? 'btn-primary' : 'btn-warning'"
            @click="selectedReport.target.status === 5 ? confirmRestoreVideo(selectedReport) : confirmOfflineVideo(selectedReport)"
          >
            {{ selectedReport.target.status === 5 ? '恢复上架' : '下架视频' }}
          </button>
          <button
            v-if="selectedReport.type === 1 && selectedReport.target && selectedReport.target.status !== 4 && selectedReport.target.status !== 5"
            class="btn btn-danger"
            @click="confirmDeleteVideo(selectedReport)"
          >
            删除视频
          </button>
          <button
            v-if="selectedReport.target && selectedReport.target.userId"
            class="btn"
            :class="selectedReport.target.userStatus === 0 ? 'btn-primary' : 'btn-danger'"
            @click="selectedReport.target.userStatus === 0 ? confirmUnbanUser(selectedReport) : confirmBanUser(selectedReport)"
          >
            {{ selectedReport.target.userStatus === 0 ? '恢复使用' : '封禁用户' }}
          </button>
        </div>
      </div>
    </Modal>

    <!-- 处理举报模态框 -->
    <Modal
      v-model:visible="handleModalVisible"
      title="处理举报"
      :width="500"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="closeHandleModal"
    >
      <div v-if="handleForm.reportId" class="handle-form">
        <div class="form-item">
          <label class="form-label">处理结果:</label>
          <select v-model="handleForm.status" class="form-select">
            <option :value="1">通过</option>
            <option :value="2">驳回</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">处罚措施:</label>
          <select v-model="handleForm.penalty" class="form-select">
            <option :value="undefined">无处罚</option>
            <!-- <option :value="1">警告</option>
            <option :value="2">限制</option>
            <option :value="3">封禁</option> -->
            <option :value="4">下架</option>
          </select>
        </div>
        <div class="form-item">
          <label class="form-label">处理说明:</label>
          <textarea
            v-model="handleForm.handleResult"
            class="form-textarea"
            placeholder="请输入处理说明"
            rows="4"
          ></textarea>
        </div>
        <div class="form-actions">
          <button class="btn btn-secondary" @click="closeHandleModal">取消</button>
          <button class="btn btn-primary" @click="submitHandleReport">提交</button>
        </div>
      </div>
    </Modal>

    <!-- 编辑视频模态框 -->
    <Modal
      v-model:visible="videoEditVisible"
      title="编辑视频信息"
      :width="600"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="closeVideoEditModal"
    >
      <div v-if="videoEditForm.videoId" class="video-edit-form">
        <div class="form-item">
          <label class="form-label">视频标题:</label>
          <input
            v-model="videoEditForm.title"
            type="text"
            class="form-input"
            placeholder="请输入视频标题"
          />
        </div>
        <div class="form-item">
          <label class="form-label">视频描述:</label>
          <textarea
            v-model="videoEditForm.description"
            class="form-textarea"
            placeholder="请输入视频描述"
            rows="4"
          ></textarea>
        </div>
        <div class="form-actions">
          <button class="btn btn-secondary" @click="closeVideoEditModal">取消</button>
          <button class="btn btn-primary" @click="submitVideoEdit">保存</button>
        </div>
      </div>
    </Modal>

    <!-- 确认对话框 -->
    <Modal
      v-model:visible="confirmVisible"
      :title="confirmTitle"
      :width="400"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="cancelConfirm"
    >
      <div class="confirm-content">
        <p>{{ confirmMessage }}</p>
        <div class="form-actions">
          <button class="btn btn-secondary" @click="cancelConfirm">取消</button>
          <button
            class="btn"
            :class="confirmType === 'danger' ? 'btn-danger' : 'btn-primary'"
            @click="submitConfirm"
          >
            确认
          </button>
        </div>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { message } from 'ant-design-vue'
import {
  getReports,
  getReportDetail,
  handleReport,
  offlineVideo,
  deleteVideo,
  updateVideo,
  banUser,
  unbanUser,
  restoreVideo,
  type Report,
  type ReportDetail
} from '../api/reports'
import PaginationControls from '../components/PaginationControls.vue'
import Modal from '../components/Modal.vue'

// 类型定义
interface Filters {
  type?: number
  status?: number
  reason?: number
  keyword?: string
}

interface PaginationState {
  current: number
  size: number
  total: number
}

interface HandleForm {
  reportId: number | null
  status: number
  handleResult: string
  penalty?: number
}

interface VideoEditForm {
  videoId: number | null
  title: string
  description: string
}

// 响应式数据
const loading = ref(false)
const reports = ref<Report[]>([])
const detailVisible = ref(false)
const selectedReport = ref<ReportDetail | null>(null)
const detailVideoUrl = ref('') // 详情页视频URL

// 处理模态框
const handleModalVisible = ref(false)
const handleForm = reactive<HandleForm>({
  reportId: null,
  status: 1,
  handleResult: '',
  penalty: undefined
})

// 视频编辑模态框
const videoEditVisible = ref(false)
const videoEditForm = reactive<VideoEditForm>({
  videoId: null,
  title: '',
  description: ''
})

// 确认对话框
const confirmVisible = ref(false)
const confirmTitle = ref('')
const confirmMessage = ref('')
const confirmType = ref<'primary' | 'danger'>('primary')
const confirmAction = ref<() => void>(() => {})

// 筛选条件
const filters = reactive<Filters>({
  type: undefined,
  status: undefined,
  reason: undefined,
  keyword: ''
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

// 加载举报列表
const loadReports = async () => {
  loading.value = true
  try {
    const params = {
      page: pagination.current - 1,
      size: pagination.size,
      type: filters.type,
      status: filters.status,
      reason: filters.reason,
      keyword: filters.keyword || undefined
    }

    const response = await getReports(params)

    // 处理返回数据，提取target信息用于列表展示
    reports.value = (response.data || []).map((report: any) => ({
      ...report,
      targetTitle: report.target?.title,
      targetCover: report.target?.cover,
      targetVideoUrl: report.target?.videoUrl,
      targetNickname: report.target?.nickname,
      targetUsername: report.target?.username,
      targetAvatar: report.target?.avatar,
      targetUserId: report.target?.userId
    }))
    pagination.total = response.total || 0
  } catch (error: any) {
    console.error('加载举报列表失败:', error)
    message.error('加载举报列表失败: ' + (error.response?.data?.message || error.message))
  } finally {
    loading.value = false
  }
}

const handleSearch = () => {
  pagination.current = 1
  loadReports()
}

const handlePageChange = (page: number) => {
  pagination.current = page
  loadReports()
}

const handlePageSizeChange = (size: number) => {
  pagination.size = size
  pagination.current = 1
  loadReports()
}

const handleReset = () => {
  filters.type = undefined
  filters.status = undefined
  filters.reason = undefined
  filters.keyword = ''
  pagination.current = 1
  loadReports()
}

// 查看举报详情
const viewReportDetail = async (report: Report) => {
  try {
    const detail = await getReportDetail(report.id)
    selectedReport.value = detail

    // 从target中提取视频URL用于播放
    if (detail.target && detail.type === 1) {
      detailVideoUrl.value = detail.target.videoUrl || ''
    } else {
      detailVideoUrl.value = ''
    }

    detailVisible.value = true
  } catch (error: any) {
    console.error('获取举报详情失败:', error)
    message.error('获取举报详情失败: ' + (error.response?.data?.message || error.message))
  }
}

const closeDetail = () => {
  detailVisible.value = false
  selectedReport.value = null
}

// 打开处理模态框
const openHandleModal = (report: Report | ReportDetail) => {
  handleForm.reportId = report.id
  handleForm.status = 1
  handleForm.handleResult = ''
  handleForm.penalty = undefined
  handleModalVisible.value = true
}

const closeHandleModal = () => {
  handleModalVisible.value = false
  handleForm.reportId = null
}

// 提交处理举报
const submitHandleReport = async () => {
  if (!handleForm.reportId) return

  try {
    await handleReport(handleForm.reportId, {
      status: handleForm.status,
      handleResult: handleForm.handleResult,
      penalty: handleForm.penalty
    })
    message.success('举报处理成功')
    closeHandleModal()
    closeDetail()
    loadReports()
  } catch (error: any) {
    console.error('处理举报失败:', error)
    message.error('处理举报失败: ' + (error.response?.data?.message || error.message))
  }
}

// 打开视频编辑模态框
const openVideoEditModal = (report: ReportDetail) => {
  if (!report.target) return

  videoEditForm.videoId = report.target.id || report.targetId || null
  videoEditForm.title = report.target.title || ''
  videoEditForm.description = report.target.description || ''
  videoEditVisible.value = true
}

const closeVideoEditModal = () => {
  videoEditVisible.value = false
  videoEditForm.videoId = null
}

// 提交视频编辑
const submitVideoEdit = async () => {
  if (!videoEditForm.videoId || !selectedReport.value) return

  try {
    await updateVideo(selectedReport.value.id, {
      videoId: videoEditForm.videoId,
      title: videoEditForm.title,
      description: videoEditForm.description
    })
    message.success('视频信息更新成功')
    closeVideoEditModal()
    // 刷新详情
    if (selectedReport.value) {
      const detail = await getReportDetail(selectedReport.value.id)
      selectedReport.value = detail
    }
  } catch (error: any) {
    console.error('更新视频失败:', error)
    message.error('更新视频失败: ' + (error.response?.data?.message || error.message))
  }
}

// 确认下架视频
const confirmOfflineVideo = (report: ReportDetail) => {
  confirmTitle.value = '下架视频'
  confirmMessage.value = '确定要下架该视频吗？下架后用户将无法查看。'
  confirmType.value = 'danger'
  confirmAction.value = async () => {
    if (!report.target) return
    const videoId = report.target.id || report.targetId
    if (!videoId) return

    try {
      await offlineVideo(report.id, videoId)
      message.success('视频下架成功')
      cancelConfirm()
      // 刷新详情
      const detail = await getReportDetail(report.id)
      selectedReport.value = detail
      loadReports()
    } catch (error: any) {
      console.error('下架视频失败:', error)
      message.error('下架视频失败: ' + (error.response?.data?.message || error.message))
    }
  }
  confirmVisible.value = true
}

// 确认删除视频
const confirmDeleteVideo = (report: ReportDetail) => {
  confirmTitle.value = '删除视频'
  confirmMessage.value = '确定要删除该视频吗？此操作不可恢复！'
  confirmType.value = 'danger'
  confirmAction.value = async () => {
    if (!report.target) return
    const videoId = report.target.id || report.targetId
    if (!videoId) return

    try {
      await deleteVideo(report.id, videoId)
      message.success('视频删除成功')
      cancelConfirm()
      closeDetail()
      loadReports()
    } catch (error: any) {
      console.error('删除视频失败:', error)
      message.error('删除视频失败: ' + (error.response?.data?.message || error.message))
    }
  }
  confirmVisible.value = true
}

// 确认封禁用户
const confirmBanUser = (report: ReportDetail) => {
  confirmTitle.value = '封禁用户'
  confirmMessage.value = '确定要封禁该用户吗？封禁后该用户将无法登录。'
  confirmType.value = 'danger'
  confirmAction.value = async () => {
    if (!report.target) return
    const userId = report.target.userId || report.targetId
    if (!userId) return

    try {
      await banUser(report.id, userId)
      message.success('用户封禁成功')
      cancelConfirm()
      // 刷新详情
      const detail = await getReportDetail(report.id)
      selectedReport.value = detail
    } catch (error: any) {
      console.error('封禁用户失败:', error)
      message.error('封禁用户失败: ' + (error.response?.data?.message || error.message))
    }
  }
  confirmVisible.value = true
}

// 确认恢复用户
const confirmUnbanUser = (report: ReportDetail) => {
  confirmTitle.value = '恢复用户'
  confirmMessage.value = '确定要恢复该用户的使用权限吗？'
  confirmType.value = 'primary'
  confirmAction.value = async () => {
    if (!report.target) return
    const userId = report.target.userId || report.targetId
    if (!userId) return

    try {
      await unbanUser(report.id, userId)
      message.success('用户恢复成功')
      cancelConfirm()
      // 刷新详情
      const detail = await getReportDetail(report.id)
      selectedReport.value = detail
    } catch (error: any) {
      console.error('恢复用户失败:', error)
      message.error('恢复用户失败: ' + (error.response?.data?.message || error.message))
    }
  }
  confirmVisible.value = true
}

// 确认恢复视频上架
const confirmRestoreVideo = (report: ReportDetail) => {
  confirmTitle.value = '恢复视频'
  confirmMessage.value = '确定要恢复该视频上架吗？'
  confirmType.value = 'primary'
  confirmAction.value = async () => {
    if (!report.target) return
    const videoId = report.target.id || report.targetId
    if (!videoId) return

    try {
      await restoreVideo(report.id, videoId)
      message.success('视频恢复成功')
      cancelConfirm()
      // 刷新详情
      const detail = await getReportDetail(report.id)
      selectedReport.value = detail
    } catch (error: any) {
      console.error('恢复视频失败:', error)
      message.error('恢复视频失败: ' + (error.response?.data?.message || error.message))
    }
  }
  confirmVisible.value = true
}

const cancelConfirm = () => {
  confirmVisible.value = false
  confirmAction.value = () => {}
}

const submitConfirm = () => {
  confirmAction.value()
}

// 图片加载失败处理
const handleImageError = (event: Event) => {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
}

// 格式化日期
const formatDate = (dateStr: string): string => {
  if (!dateStr) return '-'
  const date = new Date(dateStr)
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

// 格式化日期时间
const formatDateTime = (dateStr: string): string => {
  if (!dateStr) return '-'
  const date = new Date(dateStr)
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  const hours = String(date.getHours()).padStart(2, '0')
  const minutes = String(date.getMinutes()).padStart(2, '0')
  return `${year}-${month}-${day} ${hours}:${minutes}`
}

// 获取类型样式类
const getTypeClass = (type: number): string => {
  return `type-${type}`
}

// 获取原因样式类
const getReasonClass = (reason: number): string => {
  return `reason-${reason}`
}

// 获取状态样式类
const getStatusClass = (status: number): string => {
  return `status-${status}`
}

// 获取目标显示文本
const getTargetDisplay = (report: Report): string => {
  if (report.type === 3) return `评论 #${report.targetId}`
  if (report.type === 4) return `直播 #${report.targetId}`
  return `#${report.targetId}`
}

// 获取用户状态文本
const getUserStatusText = (status: number): string => {
  switch (status) {
    case 0: return '已禁用'
    case 1: return '正常'
    case 2: return '待审核'
    case 3: return '已注销'
    default: return '未知'
  }
}

// 计算封面URL：优先使用数据库封面，否则使用OSS第一帧
const getCoverUrl = (report: any): string => {
  // 优先使用数据库封面
  if (report.targetCover) {
    return report.targetCover
  }
  // 如果没有封面但有视频URL，使用OSS视频截图功能生成第一帧
  if (report.targetVideoUrl) {
    const url = report.targetVideoUrl
    if (url.includes('oss-cn-') || url.includes('aliyuncs.com')) {
      const separator = url.includes('?') ? '&' : '?'
      return `${url}${separator}x-oss-process=video/snapshot,t_0,f_jpg`
    }
  }
  return ''
}

// 详情模态框中的封面URL计算
const getDetailCoverUrl = (report: any): string => {
  // 优先使用数据库封面
  if (report.target?.cover) {
    return report.target.cover
  }
  // 如果没有封面但有视频URL，使用OSS视频截图功能生成第一帧
  if (report.target?.videoUrl) {
    const url = report.target.videoUrl
    if (url.includes('oss-cn-') || url.includes('aliyuncs.com')) {
      const separator = url.includes('?') ? '&' : '?'
      return `${url}${separator}x-oss-process=video/snapshot,t_0,f_jpg`
    }
  }
  return ''
}

// 生命周期
onMounted(() => {
  loadReports()
})
</script>

<style scoped>
.reports-page {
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

/* 表格样式 */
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

.reports-table-wrapper {
  background: white;
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
  overflow: hidden;
}

.table-scroll-container {
  overflow-y: auto;
  overflow-x: auto;
}

.reports-table {
  width: 100%;
  border-collapse: collapse;
  background: white;
}

.reports-table th,
.reports-table td {
  padding: 12px 16px;
  text-align: left;
  border-bottom: 1px solid #e9ecef;
  vertical-align: middle;
}

.reports-table th {
  background: #f8f9fa;
  font-weight: 600;
  color: #495057;
  font-size: 14px;
}

.reports-table th.col-id {
  width: 80px;
}

.reports-table tbody tr:hover {
  background: #f8f9fa;
}

/* 表格单元格样式 */
.report-id {
  font-weight: 500;
  color: #495057;
}

.type-badge,
.reason-badge,
.status-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 500;
}

.type-1 { background: #e3f2fd; color: #1565c0; }
.type-2 { background: #f3e5f5; color: #7b1fa2; }
.type-3 { background: #fff3e0; color: #e65100; }
.type-4 { background: #fce4ec; color: #c2185b; }

.reason-1 { background: #fff3e0; color: #e65100; }
.reason-2 { background: #ffebee; color: #c62828; }
.reason-3 { background: #fce4ec; color: #c2185b; }
.reason-4 { background: #f3e5f5; color: #7b1fa2; }
.reason-5 { background: #eceff1; color: #546e7a; }

.status-0 { background: #fff3e0; color: #e65100; }
.status-1 { background: #e8f5e9; color: #2e7d32; }
.status-2 { background: #ffebee; color: #c62828; }
.status-3 { background: #e3f2fd; color: #1565c0; }

.penalty-text {
  font-size: 13px;
  color: #6b7280;
}

/* 目标内容样式 */
.target-cell {
  max-width: 250px;
}

.target-video {
  display: flex;
  align-items: center;
  gap: 8px;
}

.target-cover {
  width: 40px;
  height: 50px;
  object-fit: cover;
  border-radius: 4px;
  background: #f8f9fa;
}

.target-cover-placeholder {
  width: 40px;
  height: 50px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f8f9fa;
  border-radius: 4px;
  font-size: 10px;
  color: #999;
}

.target-user {
  display: flex;
  align-items: center;
  gap: 8px;
}

.target-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  object-fit: cover;
  background: #f8f9fa;
}

.target-avatar-placeholder {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f8f9fa;
  font-size: 12px;
  color: #999;
}

.target-title {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 150px;
}

/* 加载和空状态 */
.loading-cell,
.empty-cell {
  text-align: center;
  padding: 40px 16px;
  color: #6c757d;
}

.loading-spinner {
  display: inline-block;
  width: 20px;
  height: 20px;
  border: 2px solid #e9ecef;
  border-top-color: #007bff;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
  margin-right: 8px;
  vertical-align: middle;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

/* 分页固定底部 */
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

.btn-sm {
  padding: 4px 12px;
  font-size: 12px;
}

.btn-info {
  background: #17a2b8;
  color: white;
  border-color: #17a2b8;
}

.btn-info:hover {
  background: #138496;
  border-color: #117a8b;
}

.btn-warning {
  background: #ffc107;
  color: #212529;
  border-color: #ffc107;
}

.btn-warning:hover {
  background: #e0a800;
  border-color: #d39e00;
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

.action-buttons {
  display: flex;
  gap: 8px;
}

/* 详情模态框样式 */
.report-detail {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.detail-section {
  padding: 16px;
  background: #f8f9fa;
  border-radius: 8px;
}

.section-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
  margin: 0 0 16px 0;
  padding-bottom: 8px;
  border-bottom: 1px solid #e9ecef;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
}

.detail-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.detail-item.full-width {
  grid-column: span 2;
}

.detail-label {
  min-width: 80px;
  font-weight: 500;
  color: #495057;
  font-size: 14px;
}

.detail-value {
  flex: 1;
  color: #212529;
  font-size: 14px;
}

/* 视频详情 */
.target-video-detail {
  display: flex;
  gap: 24px;
}

.video-preview-container {
  flex-shrink: 0;
}

.video-preview-wrapper {
  width: 320px;
  height: 180px;
  background: #000;
  border-radius: 8px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}

.video-player-wrapper {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.detail-video-player {
  max-width: 100%;
  max-height: 100%;
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.cover-display {
  width: 100%;
  height: 100%;
}

.detail-cover-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.video-cover {
  width: 180px;
  height: 240px;
  object-fit: cover;
  border-radius: 8px;
  background: #f8f9fa;
}

.video-cover-placeholder {
  width: 180px;
  height: 240px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f8f9fa;
  border-radius: 8px;
  color: #999;
}

.video-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* 用户详情 */
.target-user-detail {
  display: flex;
  gap: 24px;
  align-items: flex-start;
}

.user-avatar-large {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  object-fit: cover;
  background: #f8f9fa;
}

.user-avatar-large-placeholder {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f8f9fa;
  color: #999;
  font-size: 14px;
}

.user-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* 操作按钮区域 */
.detail-actions {
  display: flex;
  justify-content: space-around;
  gap: 12px;
  padding-top: 16px;
  border-top: 1px solid #e9ecef;
  flex-wrap: wrap;
}

.detail-actions .btn {
  padding: 8px 20px;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  min-width: 100px;
}

.detail-actions .btn-primary {
  background: #007bff;
  color: white;
  border-color: #007bff;
}

.detail-actions .btn-primary:hover {
  background: #0056b3;
  border-color: #004085;
}

.detail-actions .btn-warning {
  background: #ffc107;
  color: #212529;
  border-color: #ffc107;
}

.detail-actions .btn-warning:hover {
  background: #e0a800;
  border-color: #d39e00;
}

.detail-actions .btn-danger {
  background: #dc3545;
  color: white;
  border-color: #dc3545;
}

.detail-actions .btn-danger:hover {
  background: #c82333;
  border-color: #bd2130;
}

/* 表单样式 */
.handle-form,
.video-edit-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.form-label {
  font-size: 14px;
  font-weight: 500;
  color: #495057;
}

.form-select,
.form-input,
.form-textarea {
  padding: 8px 12px;
  border: 1px solid #ced4da;
  border-radius: 4px;
  font-size: 14px;
  color: #495057;
  background: white;
}

.form-select:focus,
.form-input:focus,
.form-textarea:focus {
  outline: none;
  border-color: #007bff;
  box-shadow: 0 0 0 2px rgba(0, 123, 255, 0.25);
}

.form-textarea {
  resize: vertical;
  min-height: 80px;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 8px;
}

/* 确认对话框 */
.confirm-content {
  text-align: center;
}

.confirm-content p {
  font-size: 14px;
  color: #495057;
  margin-bottom: 24px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .reports-page {
    padding: 16px;
  }

  .filter-group {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-item.search-item {
    min-width: auto;
  }

  .page-title {
    font-size: 20px;
  }

  .pagination-fixed {
    left: 80px;
    width: calc(100vw - 80px);
  }

  .action-buttons {
    flex-direction: column;
  }

  .detail-grid {
    grid-template-columns: 1fr;
  }

  .detail-item.full-width {
    grid-column: span 1;
  }

  .target-video-detail,
  .target-user-detail {
    flex-direction: column;
  }

  .detail-actions {
    flex-direction: column;
  }
}
</style>
