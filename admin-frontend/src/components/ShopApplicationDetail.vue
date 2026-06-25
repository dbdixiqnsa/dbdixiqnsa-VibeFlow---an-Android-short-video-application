<template>
  <div class="shop-application-detail">
    <!-- 加载状态 -->
    <div v-if="loading" class="flex justify-center items-center py-16">
      <div class="text-center">
        <el-icon class="is-loading text-6xl text-blue-500 mb-4">
          <Loading />
        </el-icon>
        <div class="text-gray-500">正在加载申请详情...</div>
      </div>
    </div>

    <!-- 错误状态 -->
    <div v-else-if="error" class="text-center py-16">
      <div class="mb-6">
        <el-icon class="text-6xl text-red-400 mb-2">
          <Warning />
        </el-icon>
      </div>
      <el-alert
        :title="error"
        type="error"
        show-icon
        class="mb-6 max-w-md mx-auto"
      />
      <el-button @click="loadData" type="primary" size="large">重试加载</el-button>
    </div>

    <!-- 详情内容 -->
    <div v-else class="application-container">
      <!-- 状态栏 -->
      <div class="status-section mb-6">
        <div style="display: flex; align-items: center;">
          <span style="color: #6b7280;">
            申请ID: {{ application.id }} · 提交时间: {{ formatDateTime(application.submittedAt) }}
          </span>
          <el-tag :type="getStatusTagType(application.status)" size="large" style="margin-left: 32px;">
            {{ getStatusText(application.status) }}
          </el-tag>
        </div>
      </div>

      <!-- 主要内容区域 -->
      <div class="content-grid">
        <!-- 左侧：申请信息 -->
        <div class="left-panel">
          <el-card class="info-card" shadow="never">
            <template #header>
              <div class="flex items-center gap-2">
                <el-icon><DocumentChecked /></el-icon>
                <span class="font-medium">申请信息</span>
              </div>
            </template>

            <div class="info-grid">
              <!-- 基本信息 -->
              <div class="info-section">
                <h4 class="section-title">
                  <el-icon><User /></el-icon>
                  基本信息
                </h4>
                <div class="info-items">
                  <div class="info-item">
                    <span class="label">申请人ID:</span>
                    <span class="value">{{ application.userId }}</span>
                  </div>
                  <div class="info-item">
                    <span class="label">商家类型:</span>
                    <span class="value">{{ getMerchantTypeText(application.merchantType) }}</span>
                  </div>
                  <div class="info-item" v-if="application.storeName">
                    <span class="label">店铺名称:</span>
                    <span class="value">{{ application.storeName }}</span>
                  </div>
                </div>
              </div>

              <!-- 联系方式 -->
              <div class="info-section">
                <h4 class="section-title">
                  <el-icon><Phone /></el-icon>
                  联系方式
                </h4>
                <div class="info-items">
                  <div class="info-item" v-if="application.contactName">
                    <span class="label">联系人:</span>
                    <span class="value">{{ application.contactName }}</span>
                  </div>
                  <div class="info-item" v-if="application.contactPhone">
                    <span class="label">联系电话:</span>
                    <span class="value">{{ application.contactPhone }}</span>
                  </div>
                  <div class="info-item" v-if="application.contactEmail">
                    <span class="label">邮箱:</span>
                    <span class="value">{{ application.contactEmail }}</span>
                  </div>
                </div>
              </div>


              <!-- 审核信息 -->
              <div class="info-section">
                <h4 class="section-title">
                  <el-icon><Check /></el-icon>
                  审核信息
                </h4>
                <div class="info-items">
                  <div class="info-item">
                    <span class="label">审核状态:</span>
                    <el-tag :type="getStatusTagType(application.status)" size="small">
                      {{ getStatusText(application.status) }}
                    </el-tag>
                  </div>
                  <div class="info-item" v-if="application.reviewedAt">
                    <span class="label">审核时间:</span>
                    <span class="value">{{ formatDateTime(application.reviewedAt) }}</span>
                  </div>
                  <div class="info-item" v-if="application.rejectionReason">
                    <span class="label">拒绝原因:</span>
                    <span class="value text-red-600">{{ application.rejectionReason }}</span>
                  </div>
                  <div class="info-item">
                    <span class="label">创建时间:</span>
                    <span class="value">{{ formatDateTime(application.createdAt) }}</span>
                  </div>
                  <div class="info-item">
                    <span class="label">更新时间:</span>
                    <span class="value">{{ formatDateTime(application.updatedAt) }}</span>
                  </div>
                </div>
              </div>
            </div>
          </el-card>
        </div>

        <!-- 右侧：材料展示 -->
        <div class="right-panel">
          <el-card class="documents-card" shadow="never">
            <template #header>
              <div class="flex items-center justify-between">
                <div class="flex items-center gap-2">
                  <el-icon><Picture /></el-icon>
                  <span class="font-medium">申请材料</span>
                  <el-tag size="small" type="info">{{ documents.length }}</el-tag>
                </div>
                <el-button
                  v-if="documentsLoading"
                  type="text"
                  size="small"
                  :loading="documentsLoading"
                >
                  加载中...
                </el-button>
              </div>
            </template>

            <!-- 材料网格 -->
            <div v-if="!documentsLoading && documents.length > 0" class="documents-grid">
              <div
                v-for="document in documents"
                :key="document.id"
                class="document-item"
                @click="openDocumentPreview(document)"
              >
                <div class="document-thumbnail">
                  <img
                    v-if="isImage(document.url)"
                    :src="getImageUrl(document.url)"
                    :alt="document.filename || '申请材料'"
                    class="thumbnail-image"
                    @error="handleImageError"
                  />
                  <div v-else class="file-placeholder">
                    <el-icon size="24" class="text-gray-400">
                      <Document />
                    </el-icon>
                  </div>
                </div>
                <div class="document-info">
                  <div class="doc-type">
                    {{ getDocTypeText(document.docType) }}
                  </div>
                </div>
              </div>
            </div>

            <!-- 无材料状态 -->
            <div v-else-if="!documentsLoading && documents.length === 0" class="no-documents">
              <el-icon size="48" class="text-gray-300 mb-2">
                <Picture />
              </el-icon>
              <p class="text-gray-500">暂无申请材料</p>
            </div>

            <!-- 加载状态 -->
            <div v-else class="loading-documents">
              <el-icon class="is-loading text-2xl text-blue-500">
                <Loading />
              </el-icon>
              <span class="ml-2 text-gray-500">加载材料中...</span>
            </div>
          </el-card>
        </div>
      </div>

      <!-- 审批历史 -->
      <div class="history-section mt-6">
        <el-card class="history-card" shadow="never">
          <template #header>
            <div class="flex items-center gap-2">
              <el-icon><Clock /></el-icon>
              <span class="font-medium">审批历史</span>
              <el-tag size="small" type="info">{{ history.length }}/{{ historyTotal }}</el-tag>
            </div>
          </template>

          <div v-if="historyLoading" class="flex justify-center items-center py-8">
            <el-icon class="is-loading text-2xl text-blue-500">
              <Loading />
            </el-icon>
            <span class="ml-2 text-gray-500">加载历史记录中...</span>
          </div>

          <div v-else-if="history.length === 0" class="text-center py-8">
            <p class="text-gray-500">暂无审批历史</p>
          </div>

          <div v-else class="history-list">
            <div
              v-for="(record, index) in history"
              :key="record.id"
              class="history-item"
            >
              <div class="history-timeline">
                <div class="timeline-dot" :class="getTimelineDotClass(record.toStatus)"></div>
                <div v-if="index < history.length - 1" class="timeline-line"></div>
              </div>
              <div class="history-content">
                <div class="history-header">
                  <div class="history-status">
                    <el-tag size="small" :type="getStatusTagType(record.toStatus)">
                      {{ getStatusText(record.toStatus) }}
                    </el-tag>
                    <span v-if="record.fromStatus" class="status-from">
                      ({{ getStatusText(record.fromStatus) }} → {{ getStatusText(record.toStatus) }})
                    </span>
                  </div>
                  <div class="history-time">
                    {{ formatDateTime(record.createdAt) }}
                  </div>
                </div>
                <div class="history-details">
                  <div class="operator-info">
                    <span class="operator-name">{{ record.operatorName }}</span>
                  </div>
                  <div v-if="record.reason" class="history-reason">
                    <span class="reason-label">原因：</span>
                    <span class="reason-text">{{ record.reason }}</span>
                  </div>
                  <div v-if="record.note" class="history-note">
                    <span class="note-label">备注：</span>
                    <span class="note-text">{{ record.note }}</span>
                  </div>
                </div>
              </div>
            </div>

            <!-- 加载更多按钮 -->
            <div v-if="historyHasNext" class="text-center mt-4">
              <el-button
                type="text"
                :loading="loadingMore"
                @click="loadMoreHistory"
              >
                加载更多历史记录
              </el-button>
            </div>
          </div>
        </el-card>
      </div>

      <!-- 操作区域 -->
      <div class="actions-section mt-6" v-if="showActionButtons">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center gap-2">
              <el-icon><Setting /></el-icon>
              <span class="font-medium">审核备注(可选)</span>
            </div>
          </template>

          <!-- 备注输入区域 -->
          <div style="margin-bottom: 24px;">
            <el-input
              v-model="reviewNote"
              type="textarea"
              :rows="3"
              placeholder="添加审核备注（可选）"
              maxlength="500"
              show-word-limit
            />
          </div>

          <!-- 操作按钮 - 水平居中 -->
          <div style="display: flex; justify-content: center; gap: 16px;">
            <el-button
              type="success"
              size="large"
              :loading="approving"
              @click="handleApprove"
            >
              <el-icon><Check /></el-icon>
              通过申请
            </el-button>
            <el-button
              type="danger"
              size="large"
              :loading="rejecting"
              @click="showRejectDialog"
            >
              <el-icon><Close /></el-icon>
              拒绝申请
            </el-button>
          </div>
        </el-card>
      </div>
    </div>

    <!-- 拒绝原因对话框 -->
    <el-dialog
      v-model="rejectDialogVisible"
      title="拒绝申请"
      width="500px"
    >
      <div class="space-y-4">
        <div>
          <label class="block text-sm font-medium text-gray-700 mb-2">
            拒绝原因 <span class="text-red-500">*</span>
          </label>
          <el-input
            v-model="rejectReason"
            type="textarea"
            :rows="4"
            placeholder="请输入拒绝申请的原因..."
            maxlength="500"
            show-word-limit
          />
        </div>
      </div>
      <template #footer>
        <div class="flex justify-end gap-2">
          <el-button @click="rejectDialogVisible = false" size="large">取消</el-button>
          <el-button type="danger" @click="confirmReject" :loading="rejecting" size="large">
            确认拒绝
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 材料预览对话框 -->
    <el-dialog
      v-model="previewDialogVisible"
      :title="currentDocument?.filename || '材料预览'"
      width="80%"
      top="5vh"
    >
      <div v-if="currentDocument" class="preview-content">
        <!-- 图片预览 -->
        <div v-if="isImage(currentDocument.url)" class="image-preview">
          <img
            :src="getImageUrl(currentDocument.url)"
            :alt="currentDocument.filename"
            class="preview-image"
          />
        </div>

        <!-- 文件信息 -->
        <div class="file-info mt-4">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="文件类型">
              {{ getDocTypeText(currentDocument.docType) }}
            </el-descriptions-item>
            <el-descriptions-item label="文件名">
              {{ currentDocument.filename || '未命名' }}
            </el-descriptions-item>
            <el-descriptions-item label="上传时间">
              {{ formatDateTime(currentDocument.uploadedAt) }}
            </el-descriptions-item>
            <el-descriptions-item label="上传者" v-if="currentDocument.uploadedBy">
              用户{{ currentDocument.uploadedBy }}
            </el-descriptions-item>
          </el-descriptions>
        </div>
      </div>
      <template #footer>
        <div class="flex justify-between">
          <el-button @click="downloadDocument" type="primary" plain>
            <el-icon><Download /></el-icon>
            下载文件
          </el-button>
          <el-button @click="previewDialogVisible = false" size="large">关闭</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Loading,
  Warning,
  Close,
  DocumentChecked,
  User,
  Phone,
  Check,
  Picture,
  Document,
  Setting,
  Download,
  Clock
} from '@element-plus/icons-vue'
import {
  ShopApplication,
  getShopApplicationDocuments,
  getShopApplicationHistory,
  ShopApplicationDocument,
  ShopApplicationHistory,
  approveShopApplication,
  rejectShopApplication
} from '../api/shopApplications'

// Props & Emits
interface Props {
  application: ShopApplication
}

const props = defineProps<Props>()
const emit = defineEmits<{
  refresh: []
  close: []
}>()

// 响应式数据
const loading = ref(false)
const error = ref('')
const documents = ref<ShopApplicationDocument[]>([])
const documentsLoading = ref(false)
const history = ref<ShopApplicationHistory[]>([])
const historyLoading = ref(false)
const historyPage = ref(0)
const historySize = ref(5)
const historyTotal = ref(0)
const historyHasNext = ref(false)
const loadingMore = ref(false)

const rejectDialogVisible = ref(false)
const rejectReason = ref('')
const reviewNote = ref('')
const approving = ref(false)
const rejecting = ref(false)

const previewDialogVisible = ref(false)
const currentDocument = ref<ShopApplicationDocument | null>(null)

// 权限检查 - 超级管理员模式，只有待审核状态才显示操作按钮
const canApprove = computed(() => {
  return true
})

// 检查是否需要显示操作按钮
const showActionButtons = computed(() => {
  const completedStatuses = ['APPROVED', 'REJECTED']
  return !completedStatuses.includes(props.application.status)
})

// 工具函数
const getStatusText = (status: string) => {
  const statusMap: Record<string, string> = {
    'DRAFT': '草稿',
    'SUBMITTED': '待审核',
    'PLATFORM_REVIEW': '平台审核',
    'ACCOUNT_VERIFICATION': '账户验证',
    'APPROVED': '已通过',
    'REJECTED': '已拒绝',
    'CANCELLED': '已取消'
  }
  return statusMap[status] || '未知状态'
}

const getStatusTagType = (status: string) => {
  const typeMap: Record<string, string> = {
    'DRAFT': 'info',
    'SUBMITTED': 'warning',
    'PLATFORM_REVIEW': 'primary',
    'ACCOUNT_VERIFICATION': 'success',
    'APPROVED': 'success',
    'REJECTED': 'danger',
    'CANCELLED': 'info'
  }
  return typeMap[status] || 'info'
}

const getTimelineDotClass = (status: string) => {
  const classMap: Record<string, string> = {
    'DRAFT': 'info',
    'SUBMITTED': 'warning',
    'PLATFORM_REVIEW': 'primary',
    'ACCOUNT_VERIFICATION': 'success',
    'APPROVED': 'success',
    'REJECTED': 'danger',
    'CANCELLED': 'info'
  }
  return classMap[status] || 'info'
}

const getMerchantTypeText = (merchantType: string) => {
  const typeMap: Record<string, string> = {
    // 数据库枚举值映射
    'COMPANY': '企业商家',
    'SOLE_PROPRIETOR': '个体工商户',
    'INDIVIDUAL': '个人商家',
    // 小写形式兼容
    'individual': '个人商家',
    'enterprise': '企业商家',
    'store': '实体店铺'
  }
  return typeMap[merchantType] || merchantType
}

const getDocTypeText = (docType?: string) => {
  const typeMap: Record<string, string> = {
    'business_license': '营业执照',
    'legal_person_id': '身份证',
    'id_card_front': '身份证国徽面',
    'id_card_back': '身份证人像面',
    'store_photos': '店铺照片',
    'certificates': '资质证书',
    'other': '其他材料'
  }
  return typeMap[docType || ''] || (docType || '其他材料')
}

const formatDateTime = (dateString?: string) => {
  console.log('formatDateTime called with:', dateString, typeof dateString)
  if (!dateString || dateString === 'null' || dateString === '') {
    console.log('Returning - for empty/null dateString')
    return '-'
  }
  try {
    const date = new Date(dateString)
    console.log('Parsed date:', date)
    if (isNaN(date.getTime())) {
      console.log('Invalid date, returning -')
      return '-'
    }
    return date.toLocaleString('zh-CN', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit'
    })
  } catch (error) {
    console.error('Error parsing date:', error)
    return '-'
  }
}


const isImage = (url: string) => {
  const imageExtensions = ['.jpg', '.jpeg', '.png', '.gif', '.bmp', '.webp']
  const lowerUrl = url.toLowerCase()
  return imageExtensions.some(ext => lowerUrl.includes(ext))
}

const getImageUrl = (url: string) => {
  if (url.startsWith('/')) {
    return `${window.location.origin}${url}`
  }
  return url
}

// 数据加载
const loadData = async () => {
  loading.value = true
  error.value = ''

  try {
    // 并行加载材料和历史记录
    await Promise.all([
      loadDocuments(),
      loadHistory()
    ])
  } catch (err) {
    console.error('加载申请详情失败:', err)
    error.value = '加载申请详情失败，请重试'
  } finally {
    loading.value = false
  }
}

const loadDocuments = async () => {
  documentsLoading.value = true
  try {
    documents.value = await getShopApplicationDocuments(props.application.id)
  } catch (error) {
    console.error('加载申请材料失败:', error)
    ElMessage.error('加载申请材料失败')
  } finally {
    documentsLoading.value = false
  }
}

const loadHistory = async (reset: boolean = true) => {
  if (reset) {
    historyLoading.value = true
    historyPage.value = 0
    history.value = []
  } else {
    loadingMore.value = true
  }

  try {
    console.log(`Loading history: page=${historyPage.value}, reset=${reset}`)
    const result = await getShopApplicationHistory(props.application.id, historyPage.value, historySize.value)
    console.log('History result:', result)

    if (reset) {
      history.value = result.content
      console.log(`Reset history: ${result.content.length} items`)
    } else {
      const beforeCount = history.value.length
      const newItems = result.content
      console.log(`Merging ${beforeCount} existing items with ${newItems.length} new items`)
      // 强制触发响应式更新
      history.value.splice(history.value.length, 0, ...newItems)
      console.log(`After merge: ${history.value.length} total items`)
      console.log('New history items:', newItems)
    }
    historyTotal.value = result.totalElements
    historyHasNext.value = result.hasNext

    // 只在成功加载后才增加页码
    if (result.content.length > 0) {
      historyPage.value++
    }

    console.log(`History state: total=${historyTotal.value}, hasNext=${historyHasNext.value}, currentPage=${historyPage.value}`)
    console.log('Current history array length:', history.value.length)
  } catch (error) {
    console.error('加载审批历史失败:', error)
    console.error('Error details:', error.response?.data || error.message)
  } finally {
    historyLoading.value = false
    loadingMore.value = false
  }
}

const loadMoreHistory = () => {
  console.log(`Loading more history... current page: ${historyPage.value}, hasNext: ${historyHasNext.value}`)
  loadHistory(false)
}

// 事件处理
const handleApprove = async () => {
  try {
    await ElMessageBox.confirm(
      '确定要通过这个商家申请吗？',
      '确认通过',
      {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'success'
      }
    )

    approving.value = true
    await approveShopApplication(props.application.id, {
      reason: reviewNote.value || undefined
    })
    ElMessage.success('审核通过成功')
    emit('refresh')
    // 重新加载历史记录
    await loadHistory(true)
  } catch (error) {
    if (error !== 'cancel') {
      console.error('审核通过失败:', error)
      ElMessage.error('审核通过失败')
    }
  } finally {
    approving.value = false
  }
}

const showRejectDialog = () => {
  rejectReason.value = ''
  rejectDialogVisible.value = true
}

const confirmReject = async () => {
  if (!rejectReason.value.trim()) {
    ElMessage.error('请输入拒绝原因')
    return
  }

  rejecting.value = true
  try {
    await rejectShopApplication(props.application.id, {
      reason: rejectReason.value.trim()
    })
    ElMessage.success('审核拒绝成功')
    rejectDialogVisible.value = false
    emit('refresh')
    // 重新加载历史记录
    await loadHistory(true)
  } catch (error) {
    console.error('审核拒绝失败:', error)
    ElMessage.error('审核拒绝失败')
  } finally {
    rejecting.value = false
  }
}

const openDocumentPreview = (document: ShopApplicationDocument) => {
  currentDocument.value = document
  previewDialogVisible.value = true
}

const downloadDocument = () => {
  if (!currentDocument.value) return

  try {
    const link = document.createElement('a')
    link.href = getImageUrl(currentDocument.value.url)
    link.download = currentDocument.value.filename || 'download'
    link.target = '_blank'
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    ElMessage.success('开始下载文件')
  } catch (error) {
    console.error('下载失败:', error)
    ElMessage.error('下载失败')
  }
}

const handleImageError = (event: Event) => {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
  const parent = img.parentElement
  if (parent) {
    const errorDiv = document.createElement('div')
    errorDiv.className = 'w-full h-full flex flex-col items-center justify-center text-gray-400 bg-gray-50 rounded'
    errorDiv.innerHTML = `
      <svg class="w-8 h-8 mb-1" fill="currentColor" viewBox="0 0 20 20">
        <path fill-rule="evenodd" d="M4 3a2 2 0 00-2 2v10a2 2 0 002 2h12a2 2 0 002-2V5a2 2 0 00-2-2H4zm12 12H4l4-8 3 6 2-4 3 6z" clip-rule="evenodd" />
      </svg>
      <span class="text-xs">图片加载失败</span>
    `
    parent.appendChild(errorDiv)
  }
}

// 监听application ID变化，只有当切换到不同的申请时才重新加载
watch(() => props.application?.id, (newId, oldId) => {
  if (newId && newId !== oldId) {
    loadData()
  }
})

onMounted(() => {
  if (props.application) {
    loadData()
  }
})
</script>

<style scoped>

.application-container {
  padding: 24px;
}

.status-section {
  border-bottom: 1px solid #e5e7eb;
  padding-bottom: 16px;
}

.content-grid {
  display: grid;
  grid-template-columns: 1fr 400px;
  gap: 24px;
  min-height: 600px;
}

.left-panel {
  display: flex;
  flex-direction: column;
}

.right-panel {
  position: sticky;
  top: 24px;
  height: fit-content;
}

.info-card, .documents-card {
  height: 100%;
}

.info-grid {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.info-section {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  overflow: hidden;
}

.section-title {
  background: #f9fafb;
  padding: 12px 16px;
  font-weight: 600;
  color: #374151;
  border-bottom: 1px solid #e5e7eb;
  display: flex;
  align-items: center;
  gap: 8px;
}

.section-title .el-icon {
  color: #6b7280;
}

.info-items {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.info-item {
  display: flex;
  align-items: center;
  min-height: 32px;
}

.label {
  font-weight: 500;
  color: #6b7280;
  min-width: 100px;
  flex-shrink: 0;
}

.value {
  color: #111827;
  flex: 1;
  word-break: break-word;
}

.documents-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(120px, 1fr));
  gap: 16px;
  max-height: 500px;
  overflow-y: auto;
}

.document-item {
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #e5e7eb;
  background: white;
}

.document-item:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.1);
}

.document-thumbnail {
  aspect-ratio: 1;
  background: #f9fafb;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.thumbnail-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.file-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
}

.document-info {
  padding: 8px;
  background: white;
  text-align: center;
}

.doc-type {
  font-size: 12px;
  font-weight: 500;
  color: #374151;
  background: #f3f4f6;
  padding: 4px 8px;
  border-radius: 6px;
  display: inline-block;
}

.no-documents, .loading-documents {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 20px;
  color: #9ca3af;
}

.actions-section .el-card {
  border: 2px solid #e5e7eb;
}

.history-section {
  margin-top: 24px;
}

.history-card {
  height: auto;
}

.history-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.history-item {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.history-timeline {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 20px;
}

.timeline-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: #6b7280;
  border: 2px solid #ffffff;
  box-shadow: 0 0 0 1px #e5e7eb;
}

.timeline-dot.success {
  background: #10b981;
}

.timeline-dot.warning {
  background: #f59e0b;
}

.timeline-dot.danger {
  background: #ef4444;
}

.timeline-dot.info {
  background: #6b7280;
}

.timeline-line {
  width: 2px;
  height: 100%;
  background: #e5e7eb;
  margin-top: 8px;
}

.history-content {
  flex: 1;
  background: #f9fafb;
  border-radius: 8px;
  padding: 16px;
  border: 1px solid #e5e7eb;
}

.history-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.history-status {
  display: flex;
  align-items: center;
  gap: 8px;
}

.status-from {
  font-size: 12px;
  color: #6b7280;
}

.history-time {
  font-size: 12px;
  color: #9ca3af;
}

.history-details {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.operator-info {
  font-size: 14px;
  font-weight: 500;
  color: #374151;
}

.operator-name {
  color: #1f2937;
}

.history-reason,
.history-note {
  font-size: 13px;
  line-height: 1.5;
}

.reason-label,
.note-label {
  font-weight: 500;
  color: #6b7280;
  margin-right: 4px;
}

.reason-text,
.note-text {
  color: #374151;
}

.preview-content {
  max-height: 70vh;
  overflow-y: auto;
}

.image-preview {
  display: flex;
  justify-content: center;
  background: #f9fafb;
  border-radius: 8px;
  padding: 16px;
}

.preview-image {
  max-width: 100%;
  max-height: 60vh;
  object-fit: contain;
  border-radius: 4px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.1);
}

.file-info {
  margin-top: 16px;
}

/* 响应式设计 */
@media (max-width: 1200px) {
  .content-grid {
    grid-template-columns: 1fr;
    gap: 16px;
  }

  .right-panel {
    position: static;
  }

  .documents-grid {
    grid-template-columns: repeat(auto-fill, minmax(100px, 1fr));
  }
}

@media (max-width: 768px) {
  .application-container {
    padding: 16px;
  }

  .documents-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 12px;
  }

  .info-item {
    flex-direction: column;
    align-items: flex-start;
    gap: 4px;
  }

  .label {
    min-width: auto;
  }
}
</style>