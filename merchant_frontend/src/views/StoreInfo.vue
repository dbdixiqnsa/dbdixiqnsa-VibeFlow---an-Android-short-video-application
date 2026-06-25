<template>
  <div class="store-info">
    <!-- 店铺概览卡片 -->
    <el-row :gutter="20">
      <el-col :span="16">
        <el-card class="store-overview-card">
          <template #header>
            <div class="card-header">
              <el-icon><Shop /></el-icon>
              <span>店铺概览</span>
              <el-button type="primary" size="small" @click="openEditDialog">
                <el-icon><Edit /></el-icon>
                编辑信息
              </el-button>
            </div>
          </template>

          <div class="store-overview">
            <div class="store-avatar-section">
              <div class="avatar-container">
                <el-avatar
                  :size="80"
                  :src="storeInfo.logoUrl ? getProcessedImageUrl(storeInfo.logoUrl) : undefined"
                  :icon="Shop"
                  class="store-avatar"
                >
                  {{ storeInfo.name?.charAt(0) }}
                </el-avatar>
                <div class="avatar-actions">
                  <el-button type="text" size="small" @click="uploadLogoDialogVisible = true">
                    <el-icon><Upload /></el-icon>
                    更换头像
                  </el-button>
                </div>
              </div>
            </div>

            <div class="store-info-section">
              <h3 class="store-name">{{ storeInfo.name }}</h3>
              <div class="store-meta">
                <el-space wrap>
                  <el-tag :type="getStatusType(storeInfo.status)">
                    {{ getStatusText(storeInfo.status) }}
                  </el-tag>
                  <span class="meta-item">
                    <el-icon><Calendar /></el-icon>
                    创建时间：{{ formatDate(storeInfo.createdAt) }}
                  </span>
                  <span class="meta-item">
                    <el-icon><User /></el-icon>
                    店铺ID：{{ storeInfo.id }}
                  </span>
                </el-space>
              </div>

              <div class="store-description">
                <p v-if="storeInfo.description">{{ storeInfo.description }}</p>
                <p v-else class="no-description">暂无店铺描述</p>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>

      <el-col :span="8">
        <el-card class="store-stats-card">
          <template #header>
            <div class="card-header">
              <el-icon><DataLine /></el-icon>
              <span>店铺统计</span>
              <el-button type="text" size="small" @click="loadStoreStats" :class="{ 'refreshing': statsLoading }">
                <el-icon :class="{ 'spin': statsLoading }"><RefreshRight /></el-icon>
                刷新
              </el-button>
            </div>
          </template>

          <div class="stats-content" :class="{ 'stats-loading': statsLoading }">
            <div class="stats-grid">
              <div class="stat-item">
                <div class="stat-value">{{ storeStats.products }}</div>
                <div class="stat-label">商品数量</div>
              </div>
              <div class="stat-item">
                <div class="stat-value">{{ storeStats.categories }}</div>
                <div class="stat-label">分类数量</div>
              </div>
              <div class="stat-item">
                <div class="stat-value">{{ storeStats.todayOrders }}</div>
                <div class="stat-label">今日订单</div>
              </div>
              <div class="stat-item">
                <div class="stat-value">¥{{ storeStats.totalSales.toFixed(2) }}</div>
                <div class="stat-label">总销售额</div>
              </div>
            </div>

            <!-- 加载遮罩 -->
            <div v-if="statsLoading" class="stats-loading-overlay">
              <el-icon class="loading-icon"><Loading /></el-icon>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 详细信息卡片 -->
    <el-row :gutter="20" style="margin-top: 20px">
      <el-col :span="12">
        <el-card>
          <template #header>
            <div class="card-header">
              <el-icon><InfoFilled /></el-icon>
              <span>基本信息</span>
            </div>
          </template>

            <el-descriptions :column="1" size="small">
              <el-descriptions-item label="店铺名称">
                {{ storeInfo.name }}
              </el-descriptions-item>
              <el-descriptions-item label="联系电话">
                {{ storeInfo.contactPhone || '未设置' }}
              </el-descriptions-item>
              <el-descriptions-item label="联系邮箱">
                {{ storeInfo.contactEmail || '未设置' }}
              </el-descriptions-item>
            </el-descriptions>
        </el-card>
      </el-col>

      <el-col :span="12">
        <el-card>
          <template #header>
            <div class="card-header">
              <el-icon><Picture /></el-icon>
              <span>店铺图片</span>
            </div>
          </template>

          <div class="store-images">
            <div v-if="storeInfo.bannerUrl" class="image-item">
              <img
                :src="getProcessedImageUrl(storeInfo.bannerUrl)"
                alt="店铺横幅"
                class="store-image"
              />
              <div class="image-label">
                店铺横幅
                <el-button type="text" size="small" @click="uploadBannerDialogVisible = true" class="upload-btn">
                  <el-icon><Upload /></el-icon>
                  更换
                </el-button>
              </div>
            </div>

            <div v-if="storeInfo.licenseUrl" class="image-item">
              <img
                :src="getProcessedImageUrl(storeInfo.licenseUrl)"
                alt="营业执照"
                class="store-image"
              />
              <div class="image-label">
                营业执照
                <el-button type="text" size="small" @click="uploadLicenseDialogVisible = true" class="upload-btn">
                  <el-icon><Upload /></el-icon>
                  更换
                </el-button>
              </div>
            </div>

            <div v-if="!storeInfo.bannerUrl" class="upload-placeholder">
              <el-button type="primary" @click="uploadBannerDialogVisible = true" icon="Plus">
                上传店铺横幅
              </el-button>
            </div>

            <div v-if="!storeInfo.licenseUrl" class="upload-placeholder">
              <el-button type="primary" @click="uploadLicenseDialogVisible = true" icon="Plus">
                上传营业执照
              </el-button>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 编辑对话框 -->
    <el-dialog
      v-model="editDialogVisible"
      title="编辑店铺信息"
      width="600px"
      @close="resetEditForm"
    >
      <el-form
        ref="editFormRef"
        :model="editForm"
        :rules="editRules"
        label-width="100px"
      >
        <el-row :gutter="20">
          <el-col :span="24">
            <el-form-item label="店铺名称" prop="name">
              <el-input
                v-model="editForm.name"
                :maxlength="50"
                show-word-limit
                placeholder="请输入店铺名称"
              />
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="联系电话" prop="contactPhone">
              <el-input
                v-model="editForm.contactPhone"
                placeholder="请输入联系电话"
              />
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="联系邮箱" prop="contactEmail">
              <el-input
                v-model="editForm.contactEmail"
                placeholder="请输入联系邮箱"
              />
            </el-form-item>
          </el-col>

          <el-col :span="24">
            <el-form-item label="店铺描述" prop="description">
              <el-input
                v-model="editForm.description"
                type="textarea"
                :rows="3"
                :maxlength="100"
                show-word-limit
                placeholder="请输入店铺描述"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="editDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="updating" @click="handleUpdateStore">
            保存
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- 上传头像对话框 -->
    <el-dialog
      v-model="uploadLogoDialogVisible"
      title="更换店铺头像"
      width="400px"
    >
      <el-upload
        ref="uploadRef"
        :action="`${API_BASE_URL}/api/store/upload-logo`"
        :headers="uploadHeaders"
        name="logo"
        :show-file-list="false"
        :on-success="handleLogoUploadSuccess"
        :on-error="handleLogoUploadError"
        :on-progress="handleUploadProgress('logo')"
        :before-upload="beforeLogoUpload"
        class="logo-uploader"
      >
        <div class="upload-area">
          <el-icon v-if="uploadProgress.logo === 0" class="upload-icon"><Plus /></el-icon>
          <el-progress
            v-if="uploadProgress.logo > 0"
            type="circle"
            :percentage="uploadProgress.logo"
            :width="60"
            :stroke-width="4"
            class="upload-progress"
          />
          <div class="upload-text">
            {{ uploadProgress.logo > 0 ? '上传中...' : '点击上传店铺头像' }}
          </div>
          <div class="upload-hint">支持 JPG、PNG 格式，大小不超过 8MB</div>
        </div>
      </el-upload>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="uploadLogoDialogVisible = false">取消</el-button>
        </span>
      </template>
    </el-dialog>

    <!-- 上传横幅对话框 -->
    <el-dialog
      v-model="uploadBannerDialogVisible"
      title="更换店铺横幅"
      width="400px"
    >
      <el-upload
        ref="uploadRef"
        :action="`${API_BASE_URL}/api/store/upload-banner`"
        :headers="uploadHeaders"
        name="banner"
        :show-file-list="false"
        :on-success="handleBannerUploadSuccess"
        :on-error="handleBannerUploadError"
        :on-progress="handleUploadProgress('banner')"
        :before-upload="beforeBannerUpload"
        class="logo-uploader"
      >
        <div class="upload-area">
          <el-icon v-if="uploadProgress.banner === 0" class="upload-icon"><Plus /></el-icon>
          <el-progress
            v-if="uploadProgress.banner > 0"
            type="circle"
            :percentage="uploadProgress.banner"
            :width="60"
            :stroke-width="4"
            class="upload-progress"
          />
          <div class="upload-text">
            {{ uploadProgress.banner > 0 ? '上传中...' : '点击上传店铺横幅' }}
          </div>
          <div class="upload-hint">支持 JPG、PNG 格式，大小不超过 8MB</div>
        </div>
      </el-upload>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="uploadBannerDialogVisible = false">取消</el-button>
        </span>
      </template>
    </el-dialog>

    <!-- 上传营业执照对话框 -->
    <el-dialog
      v-model="uploadLicenseDialogVisible"
      title="上传营业执照"
      width="400px"
    >
      <el-upload
        ref="uploadRef"
        :action="`${API_BASE_URL}/api/store/upload-license`"
        :headers="uploadHeaders"
        name="license"
        :show-file-list="false"
        :on-success="handleLicenseUploadSuccess"
        :on-error="handleLicenseUploadError"
        :on-progress="handleUploadProgress('license')"
        :before-upload="beforeLicenseUpload"
        class="logo-uploader"
      >
        <div class="upload-area">
          <el-icon v-if="uploadProgress.license === 0" class="upload-icon"><Plus /></el-icon>
          <el-progress
            v-if="uploadProgress.license > 0"
            type="circle"
            :percentage="uploadProgress.license"
            :width="60"
            :stroke-width="4"
            class="upload-progress"
          />
          <div class="upload-text">
            {{ uploadProgress.license > 0 ? '上传中...' : '点击上传营业执照' }}
          </div>
          <div class="upload-hint">支持 JPG、PNG 格式，大小不超过 8MB</div>
        </div>
      </el-upload>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="uploadLicenseDialogVisible = false">取消</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
import {
  Shop,
  Edit,
  Upload,
  Calendar,
  User,
  InfoFilled,
  Picture,
  DataLine,
  Plus,
  RefreshRight,
  Loading
} from '@element-plus/icons-vue'
import { authApi } from '../api/auth'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || ''
import { ossApi } from '../api/oss'
const router = useRouter()

const storeInfo = ref({
  id: 0,
  name: '',
  status: '',
  createdAt: '',
  logoUrl: '',
  bannerUrl: '',
  licenseUrl: '',
  contactPhone: '',
  contactEmail: '',
  description: ''
})

const storeStats = ref({
  products: 0,
  categories: 0,
  todayOrders: 0,
  totalSales: 0
})

const editDialogVisible = ref(false)
const uploadLogoDialogVisible = ref(false)
const uploadBannerDialogVisible = ref(false)
const uploadLicenseDialogVisible = ref(false)
const updating = ref(false)
const statsLoading = ref(false)

// 上传进度
const uploadProgress = ref({
  logo: 0,
  banner: 0,
  license: 0
})
const editFormRef = ref()
const uploadRef = ref()

// 使用统一的API配置

const editForm = reactive({
  name: '',
  contactPhone: '',
  contactEmail: '',
  description: ''
})

const editRules = {
  name: [
    { required: true, message: '请输入店铺名称', trigger: 'blur' },
    { min: 2, max: 50, message: '店铺名称长度应在2-50个字符之间', trigger: 'blur' }
  ],
  contactPhone: [
    { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号码', trigger: 'blur' }
  ],
  contactEmail: [
    { type: 'email', message: '请输入正确的邮箱地址', trigger: 'blur' }
  ],
  description: [
    { max: 100, message: '描述长度不能超过100个字', trigger: 'blur' }
  ]
}

const getStatusType = (status: string) => {
  switch (status) {
    case 'ACTIVE': return 'success'
    case 'SUSPENDED': return 'warning'
    case 'CLOSED': return 'danger'
    default: return ''
  }
}

const getStatusText = (status: string) => {
  switch (status) {
    case 'ACTIVE': return '正常营业'
    case 'SUSPENDED': return '暂停营业'
    case 'CLOSED': return '已关闭'
    default: return '未知状态'
  }
}

const formatDate = (dateString: string) => {
  if (!dateString) return '-'
  return new Date(dateString).toLocaleString('zh-CN')
}

const getProcessedImageUrl = (url: string) => {
  return ossApi.getProcessedImageUrl(url)
}

// 使用computed确保headers的响应性
const uploadHeaders = computed(() => {
  const token = localStorage.getItem('merchant_token')
  console.log('Upload headers - token exists:', !!token)
  if (token) {
    console.log('Token preview:', token.substring(0, 20) + '...')
    console.log('Token length:', token.length)
    return {
      'Authorization': `Bearer ${token}`
    }
  } else {
    console.log('No token found in localStorage')
    return {}
  }
})

const resetEditForm = () => {
  editForm.name = storeInfo.value.name || ''
  editForm.contactPhone = storeInfo.value.contactPhone || ''
  editForm.contactEmail = storeInfo.value.contactEmail || ''
  editForm.description = storeInfo.value.description || ''
}

// 上传进度处理函数
const handleUploadProgress = (type: 'logo' | 'banner' | 'license') => {
  return (event: any) => {
    if (event.percent) {
      uploadProgress.value[type] = Math.round(event.percent)
    }
  }
}

// 重置上传进度
const resetUploadProgress = () => {
  uploadProgress.value = {
    logo: 0,
    banner: 0,
    license: 0
  }
}

const openEditDialog = () => {
  resetEditForm()
  editDialogVisible.value = true
}

const handleUpdateStore = async () => {
  if (!editFormRef.value) return

  try {
    await editFormRef.value.validate()
  } catch {
    return
  }

  updating.value = true

  try {
    await authApi.updateStoreInfo(editForm)

    // 更新本地数据
    Object.assign(storeInfo.value, editForm)

    // 更新localStorage中的店铺信息
    const storeData = localStorage.getItem('merchant_store')
    if (storeData) {
      const parsed = JSON.parse(storeData)
      parsed.name = editForm.name
      localStorage.setItem('merchant_store', JSON.stringify(parsed))
    }

    ElMessage.success('店铺信息更新成功')
    editDialogVisible.value = false
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '更新失败')
  } finally {
    updating.value = false
  }
}

const handleLogoUploadSuccess = (response: any, file: any) => {
  if (response.logoUrl) {
    // 更新logoUrl，后端返回的是原始URL，前端会通过getProcessedImageUrl添加时间戳
    storeInfo.value.logoUrl = response.logoUrl
    uploadProgress.value.logo = 100
    ElMessage.success('店铺头像上传成功')
    uploadLogoDialogVisible.value = false
    // 延迟重置进度
    setTimeout(() => {
      uploadProgress.value.logo = 0
    }, 1000)
  }
}

const handleLogoUploadError = () => {
  ElMessage.error('店铺头像上传失败')
}

const beforeLogoUpload = (file: File) => {
  const isValidType = ['image/jpeg', 'image/jpg', 'image/png'].includes(file.type)
  const isValidSize = file.size / 1024 / 1024 < 8

  if (!isValidType) {
    ElMessage.error('只支持 JPG、PNG 格式的图片')
    return false
  }

  if (!isValidSize) {
    ElMessage.error('图片大小不能超过 8MB')
    return false
  }

  return true
}

// Banner上传处理函数
const handleBannerUploadSuccess = (response: any, file: any) => {
  if (response.bannerUrl) {
    // 更新bannerUrl，后端返回的是原始URL，前端会通过getProcessedImageUrl添加时间戳
    storeInfo.value.bannerUrl = response.bannerUrl
    uploadProgress.value.banner = 100
    ElMessage.success('店铺横幅上传成功')
    uploadBannerDialogVisible.value = false
    // 延迟重置进度
    setTimeout(() => {
      uploadProgress.value.banner = 0
    }, 1000)
  }
}

const handleBannerUploadError = () => {
  ElMessage.error('店铺横幅上传失败')
}

const beforeBannerUpload = (file: File) => {
  const isValidType = ['image/jpeg', 'image/jpg', 'image/png'].includes(file.type)
  const isValidSize = file.size / 1024 / 1024 < 8

  if (!isValidType) {
    ElMessage.error('只支持 JPG、PNG 格式的图片')
    return false
  }

  if (!isValidSize) {
    ElMessage.error('图片大小不能超过 8MB')
    return false
  }

  return true
}

// License上传处理函数
const handleLicenseUploadSuccess = (response: any, file: any) => {
  if (response.licenseUrl) {
    // 更新licenseUrl，后端返回的是原始URL，前端会通过getProcessedImageUrl添加时间戳
    storeInfo.value.licenseUrl = response.licenseUrl
    uploadProgress.value.license = 100
    ElMessage.success('营业执照上传成功')
    uploadLicenseDialogVisible.value = false
    // 延迟重置进度
    setTimeout(() => {
      uploadProgress.value.license = 0
    }, 1000)
  }
}

const handleLicenseUploadError = () => {
  ElMessage.error('营业执照上传失败')
}

const beforeLicenseUpload = (file: File) => {
  const isValidType = ['image/jpeg', 'image/jpg', 'image/png'].includes(file.type)
  const isValidSize = file.size / 1024 / 1024 < 8

  if (!isValidType) {
    ElMessage.error('只支持 JPG、PNG 格式的图片')
    return false
  }

  if (!isValidSize) {
    ElMessage.error('图片大小不能超过 8MB')
    return false
  }

  return true
}

const loadStoreInfoFromStorage = () => {
  try {
    const storeData = localStorage.getItem('merchant_store')
    if (storeData) {
      const parsed = JSON.parse(storeData)
      storeInfo.value = { ...storeInfo.value, ...parsed }
    }
  } catch (error) {
    console.error('从本地存储加载店铺信息失败:', error)
  }
}

const loadStoreInfo = async () => {
  try {
    const response = await authApi.getStoreInfo()
    storeInfo.value = { ...storeInfo.value, ...response }
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '加载店铺信息失败')
  }
}

const loadStoreStats = async () => {
  statsLoading.value = true
  try {
    const response = await authApi.getDashboardStats()
    storeStats.value = {
      products: response.products || 0,
      categories: response.categories || 0,
      todayOrders: response.todayOrders || 0,
      totalSales: response.totalSales || 0
    }
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '获取统计数据失败')
    // 出错时设置默认值
    storeStats.value = {
      products: 0,
      categories: 0,
      todayOrders: 0,
      totalSales: 0
    }
  } finally {
    statsLoading.value = false
  }
}

onMounted(() => {
  // 检查用户是否已登录
  const token = localStorage.getItem('merchant_token')
  if (!token) {
    console.log('No token found, redirecting to login')
    router.push('/login')
    return
  }

  // 从本地存储加载店铺信息（立即显示）
  loadStoreInfoFromStorage()

  // 立即加载店铺信息（核心数据）
  loadStoreInfo()

  // 延迟加载统计数据（优先级较低）
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
      loadStoreStats()
    }, { timeout: 500 })
  } else {
    setTimeout(() => {
      loadStoreStats()
    }, 200)
  }
})
</script>

<style scoped>
.store-info {
  padding: 20px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
  color: #409eff;
}

.card-header .el-icon {
  margin-right: 8px;
}

/* 店铺概览卡片 */
.store-overview-card {
  height: 100%;
}

.store-overview {
  display: flex;
  gap: 24px;
  align-items: flex-start;
}

.store-avatar-section {
  flex-shrink: 0;
}

.avatar-container {
  text-align: center;
}

.store-avatar {
  border: 3px solid #f0f0f0;
  transition: border-color 0.3s ease;
}

.store-avatar:hover {
  border-color: #409eff;
}

.avatar-actions {
  margin-top: 8px;
}

.store-info-section {
  flex: 1;
}

.store-name {
  margin: 0 0 12px 0;
  font-size: 24px;
  font-weight: 600;
  color: #262626;
}

.store-meta {
  margin-bottom: 16px;
}

.meta-item {
  display: flex;
  align-items: center;
  gap: 4px;
  color: #8c8c8c;
  font-size: 14px;
}

.store-description {
  color: #595959;
  line-height: 1.6;
}

.no-description {
  color: #bfbfbf;
  font-style: italic;
}

/* 统计卡片 */
.store-stats-card {
  height: 100%;
}

/* 刷新按钮动画 */
.refreshing {
  opacity: 0.6;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  0% { transform: rotate(0deg); }
  100% { transform: rotate(360deg); }
}

/* 统计内容区域 */
.stats-content {
  position: relative;
  min-height: 120px;
}

.stats-loading-overlay {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(255, 255, 255, 0.8);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 10;
}

.loading-icon {
  font-size: 24px;
  color: #409eff;
  animation: spin 1s linear infinite;
}

.stats-loading .stats-grid {
  opacity: 0.6;
}

.stats-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.stat-item {
  text-align: center;
  padding: 16px;
  background: #f8f9fa;
  border-radius: 8px;
  transition: background-color 0.3s ease;
}

.stat-item:hover {
  background: #e6f7ff;
}

.stat-value {
  font-size: 24px;
  font-weight: bold;
  color: #1890ff;
  margin-bottom: 4px;
}

.stat-label {
  color: #8c8c8c;
  font-size: 12px;
}

/* 图片区域 */
.store-images {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.image-item {
  position: relative;
}

.store-image {
  width: 100%;
  height: 120px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid #e8e8e8;
  transition: transform 0.3s ease;
}

.store-image:hover {
  transform: scale(1.02);
}

.image-label {
  position: absolute;
  bottom: 8px;
  left: 8px;
  background: rgba(0, 0, 0, 0.6);
  color: white;
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
}

.no-images {
  padding: 40px 0;
}

/* 对话框样式 */
.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

/* 上传区域样式 */
.logo-uploader {
  width: 100%;
}

.upload-area {
  border: 2px dashed #d9d9d9;
  border-radius: 8px;
  padding: 40px;
  text-align: center;
  cursor: pointer;
  transition: border-color 0.3s ease;
}

.upload-area:hover {
  border-color: #409eff;
}

.upload-icon {
  font-size: 48px;
  color: #d9d9d9;
  margin-bottom: 16px;
}

.upload-text {
  font-size: 16px;
  color: #262626;
  margin-bottom: 8px;
}

.upload-hint {
  font-size: 12px;
  color: #8c8c8c;
}

.upload-progress {
  margin-bottom: 16px;
}

/* 图片上传相关样式 */
.image-label {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.upload-btn {
  color: #409eff;
  font-size: 12px;
  padding: 2px 4px;
}

.upload-btn:hover {
  background-color: rgba(64, 158, 255, 0.1);
}

.upload-placeholder {
  display: flex;
  justify-content: center;
  padding: 20px;
  border: 2px dashed #d9d9d9;
  border-radius: 8px;
  margin-bottom: 16px;
}

.upload-placeholder .el-button {
  border-radius: 6px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .store-overview {
    flex-direction: column;
    text-align: center;
  }

  .stats-grid {
    grid-template-columns: 1fr;
  }

  .store-meta .el-space {
    justify-content: center;
  }
}
</style>