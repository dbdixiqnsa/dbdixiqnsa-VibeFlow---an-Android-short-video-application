<template>
  <div class="application-documents">
    <!-- 加载状态 -->
    <div v-if="loading" class="flex justify-center items-center py-8">
      <a-spin size="default" />
      <span class="ml-2 text-gray-500">加载材料中...</span>
    </div>

    <!-- 错误状态 -->
    <div v-else-if="error" class="text-center py-8">
      <a-alert
        :message="error"
        type="error"
        show-icon
        class="mb-4"
      />
      <a-button size="small" @click="$emit('retry')">重试</a-button>
    </div>

    <!-- 无材料状态 -->
    <div v-else-if="!documents || documents.length === 0" class="text-center py-8">
      <FileTextOutlined class="text-4xl text-gray-300 mb-2" />
      <div class="text-gray-500">暂无申请材料</div>
    </div>

    <!-- 材料列表 -->
    <div v-else class="space-y-6">
      <!-- 按类型分组显示 -->
      <div
        v-for="(group, docType) in groupedDocuments"
        :key="docType"
        class="document-group"
      >
        <h4 class="text-lg font-medium text-gray-900 mb-4 flex items-center gap-2">
          <FileImageOutlined class="text-blue-500" />
          {{ getDocTypeText(docType) }}
          <a-tag size="small" class="ml-2">{{ group.length }}</a-tag>
        </h4>

        <div
          class="grid gap-4"
          :style="{ gridTemplateColumns: 'repeat(auto-fit, minmax(120px, 220px))', justifyItems: 'center' }"
        >
          <div
            v-for="document in group"
            :key="document.id"
            class="document-item"
            @click="openLightbox(document)"
            @keydown.enter="openLightbox(document)"
            @keydown.space.prevent="openLightbox(document)"
            role="button"
            tabindex="0"
            :aria-label="`查看${document.filename || '申请材料'}详情`"
          >
            <div class="relative aspect-square bg-gray-100 rounded-lg overflow-hidden border border-gray-200 cursor-pointer hover:shadow-md transition-shadow">
              <!-- 图片 -->
              <img
                v-if="isImage(document.url)"
                :src="getImageUrl(document.url)"
                :alt="`${getDocTypeText(document.docType)} - ${document.filename || '申请材料'}`"
                class="w-full h-full object-cover"
                loading="lazy"
                @error="handleImageError"
              />

              <!-- 非图片文件 -->
              <div
                v-else
                class="w-full h-full flex flex-col items-center justify-center text-gray-500"
              >
                <FileTextOutlined class="text-2xl mb-1" />
                <span class="text-xs text-center px-1 truncate w-full">
                  {{ document.filename || '文件' }}
                </span>
              </div>

              <!-- 加载占位符 -->
              <div
                v-if="imageLoading[document.id]"
                class="absolute inset-0 flex items-center justify-center bg-gray-100"
              >
                <a-spin size="small" />
              </div>
            </div>

            <!-- 文件名 -->
            <div class="mt-2 text-xs text-gray-600 text-center truncate" :title="document.filename">
              {{ document.filename || '未命名文件' }}
            </div>

            <!-- 上传时间 -->
            <div class="text-xs text-gray-400 text-center">
              {{ formatDate(document.uploadedAt) }}
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Lightbox 预览 -->
    <a-modal
      v-model:open="lightboxVisible"
      :title="currentDocument?.filename || '申请材料'"
      :footer="null"
      width="80%"
      :destroy-on-close="true"
      class="document-lightbox"
    >
      <div class="lightbox-content">
        <div v-if="currentDocument" class="text-center">
          <!-- 图片预览 -->
          <div v-if="isImage(currentDocument.url)" class="mb-4">
            <img
              :src="getImageUrl(currentDocument.url)"
              :alt="currentDocument.filename"
              class="max-w-full max-h-96 object-contain mx-auto rounded-lg shadow-sm"
            />
          </div>

          <!-- 文件信息 -->
          <div class="bg-gray-50 rounded-lg p-4 text-left">
            <div class="grid grid-cols-1 md:grid-cols-2 gap-4 text-sm">
              <div>
                <span class="font-medium text-gray-700">文件类型:</span>
                <span class="ml-2">{{ getDocTypeText(currentDocument.docType) }}</span>
              </div>
              <div>
                <span class="font-medium text-gray-700">文件名:</span>
                <span class="ml-2">{{ currentDocument.filename || '未命名' }}</span>
              </div>
              <div>
                <span class="font-medium text-gray-700">上传时间:</span>
                <span class="ml-2">{{ formatDateTime(currentDocument.uploadedAt) }}</span>
              </div>
              <div v-if="currentDocument.uploadedBy">
                <span class="font-medium text-gray-700">上传者:</span>
                <span class="ml-2">用户{{ currentDocument.uploadedBy }}</span>
              </div>
            </div>
          </div>

          <!-- 下载按钮 -->
          <div class="mt-4 flex justify-center">
            <a-button
              type="primary"
              @click="downloadDocument(currentDocument)"
              icon="download"
            >
              下载文件
            </a-button>
          </div>
        </div>
      </div>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, reactive } from 'vue'
import { message } from 'ant-design-vue'
import {
  FileTextOutlined,
  FileImageOutlined
} from '@ant-design/icons-vue'
import { ShopApplicationDocument } from '../api/shopApplications'

// Props & Emits
interface Props {
  documents: ShopApplicationDocument[]
  loading: boolean
  error: string
}

const props = defineProps<Props>()
const emit = defineEmits<{
  retry: []
}>()

// 响应式数据
const lightboxVisible = ref(false)
const currentDocument = ref<ShopApplicationDocument | null>(null)
const imageLoading = reactive<Record<number, boolean>>({})

// 计算属性
const groupedDocuments = computed(() => {
  const groups: Record<string, ShopApplicationDocument[]> = {}

  if (!props.documents) return groups

  props.documents.forEach(doc => {
    const type = doc.docType || '其他'
    if (!groups[type]) {
      groups[type] = []
    }
    groups[type].push(doc)
  })

  return groups
})

// 工具函数
const getDocTypeText = (docType?: string) => {
  const typeMap: Record<string, string> = {
    'business_license': '营业执照',
    'legal_person_id': '身份证',
    'store_photos': '店铺照片',
    'certificates': '资质证书',
    'other': '其他材料'
  }
  return typeMap[docType || ''] || (docType || '其他材料')
}

const isImage = (url: string) => {
  const imageExtensions = ['.jpg', '.jpeg', '.png', '.gif', '.bmp', '.webp']
  const lowerUrl = url.toLowerCase()
  return imageExtensions.some(ext => lowerUrl.includes(ext))
}

const getImageUrl = (url: string) => {
  // 如果是相对路径，拼接基础URL
  if (url.startsWith('/')) {
    return `${window.location.origin}${url}`
  }
  return url
}

const formatDate = (dateString: string) => {
  if (!dateString) return '-'
  const date = new Date(dateString)
  return date.toLocaleDateString('zh-CN', {
    month: '2-digit',
    day: '2-digit'
  })
}

const formatDateTime = (dateString: string) => {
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
const handleImageError = (event: Event) => {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
  const parent = img.parentElement
  if (parent) {
    const errorDiv = document.createElement('div')
    errorDiv.className = 'w-full h-full flex flex-col items-center justify-center text-gray-400'
    errorDiv.innerHTML = `
      <span class="text-lg">📷</span>
      <span class="text-xs mt-1">图片加载失败</span>
    `
    parent.appendChild(errorDiv)
  }
}

const openLightbox = (doc: ShopApplicationDocument) => {
  currentDocument.value = doc
  lightboxVisible.value = true
}

const downloadDocument = (doc: ShopApplicationDocument) => {
  try {
    const link = document.createElement('a')
    link.href = getImageUrl(doc.url)
    link.download = doc.filename || 'download'
    link.target = '_blank'
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
  } catch (error) {
    console.error('下载失败:', error)
    message.error('下载失败')
  }
}
</script>

<style scoped>
.document-item {
  transition: transform 0.2s ease;
}

.document-item:hover {
  transform: translateY(-2px);
}

.document-lightbox :deep(.ant-modal-body) {
  padding: 24px;
}

.lightbox-content img {
  max-height: 70vh;
  max-width: 80%;
  display: block;
  margin: 0 auto;
}

/* 缩小缩略图并居中显示 */
.document-item {
  max-width: 220px;
  margin: 0 auto;
}

/* 响应式设计 */
@media (max-width: 640px) {
  .application-documents .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 480px) {
  .application-documents .grid {
    grid-template-columns: repeat(1, minmax(0, 1fr));
  }
}
</style>