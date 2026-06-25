<template>
  <div class="stores-page">

    <!-- 筛选组件 -->
    <div class="filter-section">
      <div class="filter-row">
        <div class="filter-item">
          <label class="filter-label">搜索商家:</label>
          <a-input
            v-model:value="filters.keyword"
            placeholder="请输入店铺名称"
            class="filter-input"
            allow-clear
            :disabled="loading"
            @pressEnter="handleSearch"
          >
            <template #prefix>
              <SearchOutlined />
            </template>
          </a-input>
        </div>

        <div class="filter-item">
          <label class="filter-label">商家状态:</label>
          <a-select
            v-model:value="filters.status"
            class="filter-select"
            :disabled="loading"
            @change="handleFilterChange"
            allow-clear
          >
            <a-select-option value="ACTIVE">正常营业</a-select-option>
            <a-select-option value="SUSPENDED">暂停营业</a-select-option>
            <a-select-option value="CLOSED">已关闭</a-select-option>
          </a-select>
        </div>

        <div class="filter-item">
          <label class="filter-label">排序方式:</label>
          <a-select
            v-model:value="filters.sortBy"
            class="filter-select"
            :disabled="loading"
            @change="handleSortChange"
          >
            <a-select-option value="created_at">创建时间</a-select-option>
            <a-select-option value="revenue">营业额</a-select-option>
          </a-select>
        </div>

        <div class="filter-item">
          <label class="filter-label">排序顺序:</label>
          <a-select
            v-model:value="filters.sortOrder"
            class="filter-select"
            :disabled="loading"
            @change="handleSortChange"
          >
            <a-select-option value="desc">降序</a-select-option>
            <a-select-option value="asc">升序</a-select-option>
          </a-select>
        </div>

        <div class="filter-item">
          <label class="filter-label">时间范围:</label>
          <a-range-picker
            v-model:value="dateRange"
            class="filter-date-picker"
            :disabled="loading"
            format="YYYY-MM-DD"
            value-format="YYYY-MM-DD"
            @change="handleDateRangeChange"
            placeholder="请选择日期范围"
          />
        </div>

        <div class="filter-actions">
          <a-button type="primary" @click="refreshData" :loading="loading" style="margin-right: 8px;">
            <template #icon><ReloadOutlined /></template>
            刷新
          </a-button>
          <a-button @click="handleReset" class="reset-btn" :disabled="loading">
            <template #icon><ReloadOutlined /></template>
            重置
          </a-button>
        </div>
      </div>
    </div>

    <!-- 商家列表 -->
    <div class="stores-content">
      <div class="stores-list">
        <div v-for="store in stores" :key="store.id" class="store-item">
          <div class="store-row" :class="{ 'store-disabled': store.status !== 'ACTIVE' }">
            <div class="store-info">
              <div class="store-details">
                <div class="store-name">{{ store.name }}</div>
                <div class="store-meta">
                  <span class="phone-info">电话: {{ store.contactPhone }}</span>
                  <span class="status-badge" :class="getStatusClass(store.status)">
                    {{ getStatusText(store.status) }}
                  </span>
                </div>
                <div class="store-stats">
                  <span class="revenue">营业额: ¥{{ formatCurrency(store.revenue || 0) }}</span>
                  <span class="create-time">创建时间: {{ formatDateTime(store.createdAt) }}</span>
                </div>
              </div>
            </div>
            <div class="store-actions">
              <a-button size="small" @click="showStoreDetail(store)">
                <template #icon><EyeOutlined /></template>
                查看详情
              </a-button>
              <a-button
                size="small"
                :type="store.status === 'ACTIVE' ? 'danger' : 'primary'"
                @click="showStatusChangeConfirm(store)"
                v-if="canManage"
              >
                <template #icon><component :is="store.status === 'ACTIVE' ? StopOutlined : CheckCircleOutlined" /></template>
                {{ store.status === 'ACTIVE' ? '暂停营业' : '恢复营业' }}
              </a-button>
            </div>
          </div>
        </div>

        <!-- 空状态 -->
        <div v-if="stores.length === 0 && !loading" class="empty-state">
          <div class="empty-text">暂无商家数据</div>
        </div>
      </div>

      <!-- 分页组件 -->
      <div v-if="pagination.total > 0" class="pagination-section">
        <PaginationControls
          :current="pagination.current"
          :page-size="pagination.size"
          :total="pagination.total"
          :disabled="loading"
          @update:current="handlePageChange"
          @update:page-size="handlePageSizeChange"
          @change="handlePageChange"
          @size-change="handlePageSizeChange"
        />
      </div>
    </div>

    <!-- 商家详情模态框 -->
    <Modal
      v-model:visible="detailModalVisible"
      title="商家详情"
      width="800px"
      :footer="null"
    >
      <div v-if="selectedStore" class="store-detail">
        <div class="detail-section">
          <h3 class="section-title">基本信息</h3>
          <div class="info-grid">
            <div class="info-item">
              <label class="info-label">店铺名称:</label>
              <span class="info-value">{{ selectedStore.name }}</span>
            </div>
            <div class="info-item">
              <label class="info-label">联系电话:</label>
              <span class="info-value">{{ selectedStore.contactPhone }}</span>
            </div>
            <div class="info-item">
              <label class="info-label">联系邮箱:</label>
              <span class="info-value">{{ selectedStore.contactEmail }}</span>
            </div>
            <div class="info-item">
              <label class="info-label">店铺描述:</label>
              <span class="info-value">{{ selectedStore.description }}</span>
            </div>
            <div class="info-item">
              <label class="info-label">营业状态:</label>
              <span class="info-value status-badge" :class="getStatusClass(selectedStore.status)">
                {{ getStatusText(selectedStore.status) }}
              </span>
            </div>
            <div class="info-item">
              <label class="info-label">创建时间:</label>
              <span class="info-value">{{ formatDateTime(selectedStore.createdAt) }}</span>
            </div>
          </div>
        </div>

        <div v-if="selectedStore.user" class="detail-section">
          <h3 class="section-title">身份证信息</h3>
          <div class="info-grid">
            <div class="info-item">
              <label class="info-label">真实姓名:</label>
              <span class="info-value">{{ selectedStore.user.realName }}</span>
            </div>
            <div class="info-item">
              <label class="info-label">身份证号:</label>
              <div class="info-value id-card-display">
                <span>{{ displayIdCard }}</span>
                <component
                  :is="showFullIdCard ? EyeInvisibleOutlined : EyeOutlined"
                  class="eye-icon"
                  @click="toggleIdCardVisibility"
                  title="点击切换显示模式"
                />
              </div>
            </div>
            <div class="info-item id-photos-row">
              <label class="info-label">身份证照片:</label>
              <div class="info-value id-photos-container">
                <div class="id-photo-item">
                  <div class="photo-label">正面</div>
                  <div class="image-container">
                    <img v-if="selectedStore.user.idCardFrontUrl"
                         :src="selectedStore.user.idCardFrontUrl"
                         alt="身份证正面"
                         class="id-card-image clickable"
                         @click="showImageModal(selectedStore.user.idCardFrontUrl, '身份证正面')" />
                    <span v-else class="no-image-text">{{ selectedStore.user.idCardFrontUrl || '暂无' }}</span>
                  </div>
                </div>
                <div class="id-photo-item">
                  <div class="photo-label">反面</div>
                  <div class="image-container">
                    <img v-if="selectedStore.user.idCardBackUrl"
                         :src="selectedStore.user.idCardBackUrl"
                         alt="身份证反面"
                         class="id-card-image clickable"
                         @click="showImageModal(selectedStore.user.idCardBackUrl, '身份证反面')" />
                    <span v-else class="no-image-text">{{ selectedStore.user.idCardBackUrl || '暂无' }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div v-if="revenueStats" class="detail-section">
          <h3 class="section-title">营业额统计</h3>
          <div v-if="revenueStatsLoading" class="stats-loading">
            <div class="loading-text">正在加载统计数据...</div>
          </div>
          <div v-else class="revenue-stats-grid">
            <div class="stat-card">
              <div class="stat-label">总营业额</div>
              <div class="stat-value">¥{{ formatCurrency(revenueStats.totalRevenue) }}</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">订单数量</div>
              <div class="stat-value">{{ revenueStats.orderCount }}</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">平均订单金额</div>
              <div class="stat-value">¥{{ formatCurrency(revenueStats.avgOrderAmount) }}</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">今日营业额</div>
              <div class="stat-value">¥{{ formatCurrency(revenueStats.todayRevenue) }}</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">昨日营业额</div>
              <div class="stat-value">¥{{ formatCurrency(revenueStats.yesterdayRevenue) }}</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">本周营业额</div>
              <div class="stat-value">¥{{ formatCurrency(revenueStats.weekRevenue) }}</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">本月营业额</div>
              <div class="stat-value">¥{{ formatCurrency(revenueStats.monthRevenue) }}</div>
            </div>
          </div>
        </div>
      </div>
    </Modal>

    <!-- 状态变更确认模态框 -->
    <Modal
      v-model:visible="statusChangeModalVisible"
      :title="statusChangeTitle"
      :ok-loading="statusChanging"
      ok-type="danger"
      ok-text="确认"
      cancel-text="取消"
      @ok="confirmStatusChange"
      @cancel="cancelStatusChange"
    >
      <div class="status-change-confirm">
        <div class="status-warning">
          <ExclamationCircleOutlined class="warning-icon" />
          <div class="warning-content">
            <div class="warning-title">{{ statusChangeMessage }}</div>
            <div class="warning-desc">
              <p>确定要{{ selectedStore?.status === 'ACTIVE' ? '暂停' : '恢复' }}商家 "{{ selectedStore?.name }}" 的营业吗？</p>
            </div>
          </div>
        </div>
      </div>
    </Modal>

    <!-- 图片查看模态框 -->
    <Modal
      v-model:visible="imageModalVisible"
      :title="imageModalTitle"
      width="800px"
      :footer="null"
      @cancel="closeImageModal"
    >
      <div class="image-viewer">
        <img v-if="currentImageUrl" :src="currentImageUrl" alt="图片" class="viewer-image" />
        <div v-else class="no-image">无法加载图片</div>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { useAuthStore } from '../stores/auth'
import {
  SearchOutlined,
  ReloadOutlined,
  EyeOutlined,
  StopOutlined,
  CheckCircleOutlined,
  ExclamationCircleOutlined,
  EyeInvisibleOutlined
} from '@ant-design/icons-vue'
import PaginationControls from '../components/PaginationControls.vue'
import { getStores, getStoreDetail, updateStoreStatus, getStoreRevenueStats, type Store, type StoresResponse, type RevenueStats } from '../api/stores'

// 权限检查
const authStore = useAuthStore()
const canManage = computed(() => authStore.hasPermission('merchant.view'))

// 数据状态
const loading = ref(false)
const stores = ref<Store[]>([])
let abortController: AbortController | null = null

// 分页状态
interface PaginationState {
  current: number
  size: number
  total: number
}

const pagination = reactive<PaginationState>({
  current: 1,
  size: 10,
  total: 0
})

// 筛选状态
const filters = reactive({
  keyword: '',
  status: undefined as string | undefined,
  sortBy: 'created_at',
  sortOrder: 'desc'
})

// 日期范围状态
const dateRange = ref<[string, string] | null>(null)

// 模态框状态
const detailModalVisible = ref(false)
const statusChangeModalVisible = ref(false)
const imageModalVisible = ref(false)
const statusChanging = ref(false)

// 选中状态
const selectedStore = ref<Store | null>(null)

// 营业额统计状态
const revenueStats = ref<RevenueStats | null>(null)
const revenueStatsLoading = ref(false)

// 图片查看状态
const currentImageUrl = ref('')
const imageModalTitle = ref('')

// 身份证号显示状态
const showFullIdCard = ref(false)

// 计算属性
const statusChangeTitle = computed(() => {
  return selectedStore.value?.status === 'ACTIVE' ? '暂停营业确认' : '恢复营业确认'
})

const statusChangeMessage = computed(() => {
  return selectedStore.value?.status === 'ACTIVE' ? '暂停营业后，该商家将无法正常经营' : '恢复营业后，该商家可以正常经营'
})

// 身份证号显示计算属性
const displayIdCard = computed(() => {
  if (!selectedStore.value?.user?.idCard) return ''
  return showFullIdCard.value
    ? (selectedStore.value.user.fullIdCard || selectedStore.value.user.idCard.replace(/\*/g, ''))
    : selectedStore.value.user.idCard
})

// 商家接口定义已从API文件中导入

// 工具函数
const formatCurrency = (amount: number) => {
  return new Intl.NumberFormat('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  }).format(amount)
}

const formatDateTime = (dateTimeStr: string) => {
  if (!dateTimeStr) return ''
  const date = new Date(dateTimeStr)
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  const hours = String(date.getHours()).padStart(2, '0')
  const minutes = String(date.getMinutes()).padStart(2, '0')
  const seconds = String(date.getSeconds()).padStart(2, '0')
  return `${year}-${month}-${day} ${hours}:${minutes}:${seconds}`
}

const getStatusText = (status: string) => {
  const statusMap = {
    ACTIVE: '正常营业',
    SUSPENDED: '暂停营业',
    CLOSED: '已关闭'
  }
  return statusMap[status as keyof typeof statusMap] || status
}

const getStatusClass = (status: string) => {
  const classMap = {
    ACTIVE: 'status-active',
    SUSPENDED: 'status-suspended',
    CLOSED: 'status-closed'
  }
  return classMap[status as keyof typeof classMap] || ''
}

// 加载商家数据
const loadStores = async () => {
  // 取消之前的请求
  if (abortController) {
    abortController.abort()
  }

  abortController = new AbortController()
  const signal = abortController.signal

  try {
    loading.value = true

    const params = {
      page: pagination.current - 1, // 后端分页从0开始
      size: pagination.size,
      keyword: filters.keyword.trim() || undefined,
      status: filters.status,
      sortBy: filters.sortBy,
      sortOrder: filters.sortOrder
    }

    const response: StoresResponse = await getStores(params)

    // 检查是否已被取消
    if (signal.aborted) return

    stores.value = response.stores
    pagination.total = response.total

  } catch (error) {
    if (signal.aborted) return

    console.error('加载商家失败:', error)
    message.error('加载商家失败')
  } finally {
    if (!signal.aborted) {
      loading.value = false
    }
  }
}

// 事件处理函数
const handleSearch = () => {
  if (loading.value) return
  pagination.current = 1
  loadStores()
}

const handleFilterChange = () => {
  if (loading.value) return
  pagination.current = 1
  loadStores()
}

const handleSortChange = () => {
  if (loading.value) return
  pagination.current = 1
  loadStores()
}

const handlePageChange = (page: number) => {
  if (loading.value) return
  pagination.current = page
  loadStores()
}

const handlePageSizeChange = (size: number) => {
  if (loading.value) return
  pagination.size = size
  pagination.current = 1
  loadStores()
}

const handleDateRangeChange = (dates: [string, string] | null) => {
  if (loading.value) return
  dateRange.value = dates
  pagination.current = 1
  loadStores()
}

const handleReset = () => {
  if (loading.value) return
  Object.assign(filters, {
    keyword: '',
    status: undefined,
    sortBy: 'created_at',
    sortOrder: 'desc'
  })
  dateRange.value = null
  pagination.current = 1
  loadStores()
}

const refreshData = () => {
  loadStores()
}

// 加载营业额统计数据
const loadRevenueStats = async (storeId: number) => {
  try {
    revenueStatsLoading.value = true
    const startDate = dateRange.value ? dateRange.value[0] : undefined
    const endDate = dateRange.value ? dateRange.value[1] : undefined
    const stats = await getStoreRevenueStats(storeId, startDate, endDate)
    revenueStats.value = stats
  } catch (error: any) {
    console.error('获取营业额统计失败:', error)
    message.error(error.response?.data?.error || '获取营业额统计失败')
    revenueStats.value = null
  } finally {
    revenueStatsLoading.value = false
  }
}

const showStoreDetail = async (store: Store) => {
  try {
    const storeDetail = await getStoreDetail(store.id)
    selectedStore.value = storeDetail
    detailModalVisible.value = true

    // 加载营业额统计数据
    await loadRevenueStats(store.id)
  } catch (error: any) {
    console.error('获取商家详情失败:', error)
    message.error(error.response?.data?.error || '获取商家详情失败')
  }
}

const showStatusChangeConfirm = (store: Store) => {
  selectedStore.value = store
  statusChangeModalVisible.value = true
}

const confirmStatusChange = async () => {
  if (!selectedStore.value) return

  try {
    statusChanging.value = true

    const newStatus = selectedStore.value.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'

    await updateStoreStatus(selectedStore.value.id, newStatus)

    // 更新本地状态
    selectedStore.value.status = newStatus

    message.success(`${newStatus === 'ACTIVE' ? '恢复营业' : '暂停营业'}成功`)
    statusChangeModalVisible.value = false
    selectedStore.value = null

    // 重新加载数据
    loadStores()

  } catch (error: any) {
    console.error('状态变更失败:', error)
    message.error(error.response?.data?.error || '操作失败')
  } finally {
    statusChanging.value = false
  }
}

const cancelStatusChange = () => {
  statusChangeModalVisible.value = false
  selectedStore.value = null
}

const showImageModal = (imageUrl: string, title: string) => {
  currentImageUrl.value = imageUrl
  imageModalTitle.value = title
  imageModalVisible.value = true
}

const closeImageModal = () => {
  imageModalVisible.value = false
  currentImageUrl.value = ''
  imageModalTitle.value = ''
}

const toggleIdCardVisibility = () => {
  showFullIdCard.value = !showFullIdCard.value
}

// 页面初始化
onMounted(() => {
  loadStores()
})
</script>

<style scoped>
.stores-page {
  padding: 1.5rem;
  height: 100%;
  display: flex;
  flex-direction: column;
  padding-bottom: 80px; /* 为固定分页组件预留空间 */
}

.page-header {
  margin-bottom: 1.5rem;
}

.page-title {
  font-size: 1.875rem;
  font-weight: 600;
  color: #111827;
  margin: 0;
}

.page-actions {
  display: flex;
  gap: 0.5rem;
}

.stores-content {
  flex: 1;
  overflow-y: auto;
}

.stores-list {
  background: white;
  border-radius: 0.5rem;
  border: 1px solid #e5e7eb;
  max-height: 600px;
  overflow-y: auto;
}

.store-item {
  border-bottom: 1px solid #f3f4f6;
}

.store-item:last-child {
  border-bottom: none;
}

.store-row {
  display: flex;
  align-items: center;
  padding: 1rem;
  transition: all 0.2s ease;
  border-bottom: 1px solid #f3f4f6;
}

.store-row:hover {
  background-color: #f9fafb;
}

.store-row:last-child {
  border-bottom: none;
}

.store-disabled {
  opacity: 0.6;
  background-color: #f9fafb;
}

.store-info {
  flex: 1;
  display: flex;
  align-items: flex-start;
  flex-direction: column;
}

.store-details {
  flex: 1;
  min-width: 0;
}

.store-name {
  font-size: 1rem;
  font-weight: 600;
  color: #111827;
  margin-bottom: 0.25rem;
}

.store-meta {
  display: flex;
  align-items: center;
  gap: 1rem;
  font-size: 0.875rem;
  color: #6b7280;
  margin-bottom: 0.25rem;
  flex-wrap: wrap;
}

.contact-info,
.phone-info {
  color: #6b7280;
}

.status-badge {
  padding: 0.125rem 0.25rem;
  border-radius: 0.25rem;
  font-size: 0.75rem;
  font-weight: 500;
  text-transform: uppercase;
  display: inline-block;
  width: fit-content;
}

.status-active {
  background-color: #dcfce7;
  color: #166534;
}

.status-suspended {
  background-color: #fef3c7;
  color: #92400e;
}

.status-closed {
  background-color: #fee2e2;
  color: #991b1b;
}

.store-stats {
  display: flex;
  gap: 0.75rem;
  font-size: 0.75rem;
  color: #9ca3af;
}

.revenue {
  color: #059669;
  font-weight: 500;
}

.create-time {
  color: #9ca3af;
}

.store-actions {
  display: flex;
  gap: 0.5rem;
  flex-shrink: 0;
}

.empty-state {
  text-align: center;
  padding: 3rem;
}

.empty-text {
  font-size: 1.125rem;
  color: #6b7280;
  margin-bottom: 1.5rem;
}

/* 分页组件样式 - 固定在底部 */
.pagination-section {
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
.ant-layout-has-sider .ant-layout-sider-collapsed ~ .ant-layout .pagination-section {
  left: 80px;
  width: calc(100vw - 80px);
}

.pagination-section > * {
  pointer-events: auto;
  width: 100%;
  max-width: none;
  display: flex;
  justify-content: center;
}

/* 调整分页组件在固定底部的显示 */
.pagination-section ::v-deep .el-pagination {
  margin: 0 auto;
  display: inline-flex;
}

.store-detail {
  max-height: 70vh;
  overflow-y: auto;
  padding: 0.5rem 0; /* 添加一些内边距 */
}

.detail-section {
  margin-bottom: 2rem;
}

.detail-section:last-child {
  margin-bottom: 0;
}

.section-title {
  font-size: 1.125rem;
  font-weight: 600;
  color: #111827;
  margin-bottom: 1rem;
  padding-bottom: 0.5rem;
  border-bottom: 1px solid #e5e7eb;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 1.25rem;
}

.info-item {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}

.info-label {
  font-size: 0.875rem;
  font-weight: 500;
  color: #6b7280;
}

.info-value {
  font-size: 0.875rem;
  color: #111827;
  word-break: break-word;
  min-height: 24px; /* 确保有足够的空间容纳图片的hover效果 */
}

.id-card-image {
  max-width: 200px;
  max-height: 130px;
  border-radius: 6px;
  border: 1px solid #e5e7eb;
  cursor: pointer;
  transition: all 0.2s ease;
  object-fit: cover;
  position: relative;
}

.id-card-image:hover {
  border-color: #3b82f6;
  box-shadow: 0 4px 12px rgba(59, 130, 246, 0.15);
  transform: translateY(-2px);
}

/* 为图片容器添加样式 */
.image-container {
  overflow: hidden; /* 防止阴影溢出 */
  border-radius: 6px;
}

/* 身份证照片行特殊样式 */
.id-photos-row {
  grid-column: 1 / -1; /* 跨越所有列 */
}

.id-photos-container {
  display: flex;
  gap: 1rem;
  align-items: flex-start;
}

.id-photo-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  align-items: center;
}

.photo-label {
  font-size: 0.75rem;
  font-weight: 500;
  color: #6b7280;
  background: #f3f4f6;
  padding: 0.25rem 0.5rem;
  border-radius: 0.25rem;
  min-width: 40px;
  text-align: center;
}

.no-image-text {
  color: #9ca3af;
  font-size: 0.875rem;
  padding: 1rem;
  text-align: center;
  display: block;
}

.clickable {
  cursor: pointer;
  transition: all 0.2s ease;
}

.clickable:hover {
  box-shadow: 0 4px 8px rgba(0, 0, 0, 0.15);
}

.status-change-confirm {
  padding: 1rem 0;
}

.status-warning {
  display: flex;
  gap: 1rem;
  align-items: flex-start;
}

.warning-icon {
  color: #f59e0b;
  font-size: 1.25rem;
  flex-shrink: 0;
  margin-top: 0.125rem;
}

.warning-content {
  flex: 1;
}

.warning-title {
  font-weight: 600;
  color: #111827;
  margin-bottom: 0.5rem;
}

.warning-desc {
  color: #6b7280;
}

.warning-desc p {
  margin: 0;
}

/* 图片查看器样式 */
.image-viewer {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 300px;
  padding: 1rem 0;
}

.viewer-image {
  max-width: 100%;
  max-height: 500px;
  border-radius: 8px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
  object-fit: contain;
}

.no-image {
  color: #6b7280;
  font-size: 1rem;
  text-align: center;
}

/* 身份证号显示样式 */
.id-card-display {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.eye-icon {
  color: #6b7280;
  cursor: pointer;
  font-size: 1rem;
  transition: color 0.2s ease;
}

.eye-icon:hover {
  color: #1890ff;
}

/* 营业额统计样式 */
.revenue-stats-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 1rem;
  margin-top: 1rem;
}

.stat-card {
  background: #ffffff;
  border: 1px solid #e5e7eb;
  border-radius: 0.5rem;
  padding: 1.5rem;
  text-align: center;
  transition: all 0.2s ease;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1), 0 1px 2px rgba(0, 0, 0, 0.06);
}

.stat-card:hover {
  box-shadow: 0 4px 6px rgba(0, 0, 0, 0.07), 0 2px 4px rgba(0, 0, 0, 0.06);
  border-color: #d1d5db;
}


.stat-label {
  font-size: 0.875rem;
  font-weight: 600;
  color: #64748b;
  margin-bottom: 0.75rem;
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.stat-value {
  font-size: 1.5rem;
  font-weight: 800;
  color: #1e293b;
  margin-bottom: 0.25rem;
  background: linear-gradient(135deg, #1e293b 0%, #475569 100%);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}

.stat-trend {
  font-size: 0.75rem;
  font-weight: 500;
  color: #10b981;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.25rem;
}

.stat-trend.negative {
  color: #ef4444;
}

.stats-loading {
  text-align: center;
  padding: 3rem;
  color: #64748b;
  background: #f8fafc;
  border-radius: 0.75rem;
  border: 1px solid #e2e8f0;
}

.loading-text {
  font-size: 0.875rem;
  font-weight: 500;
}

/* 筛选组件样式 */
.filter-section {
  margin-bottom: 1.5rem;
  padding: 1rem;
  background: white;
  border-radius: 0.5rem;
  border: 1px solid #e5e7eb;
}

.filter-row {
  display: flex;
  gap: 1rem;
  align-items: center;
  flex-wrap: wrap;
}

.filter-item {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.filter-label {
  font-size: 0.875rem;
  font-weight: 500;
  color: #374151;
  white-space: nowrap;
  min-width: 80px;
}

.filter-input {
  width: 200px;
}

.filter-select {
  width: 120px;
}

.filter-actions {
  margin-left: auto;
}

.filter-date-picker {
  width: 240px;
}

.reset-btn {
  background: #f3f4f6;
  border-color: #d1d5db;
  color: #374151;
}

.reset-btn:hover {
  background: #e5e7eb;
  border-color: #9ca3af;
  color: #111827;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .stores-page {
    padding: 1rem;
  }

  .store-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 0.75rem;
  }

  .store-actions {
    width: 100%;
    justify-content: flex-end;
  }

  .filter-row {
    flex-direction: column;
    align-items: stretch;
    gap: 0.75rem;
  }

  .filter-item {
    width: 100%;
  }

  .filter-input,
  .filter-select {
    width: 100%;
  }

  .filter-actions {
    margin-left: 0;
    margin-top: 0.5rem;
  }

  .info-grid {
    grid-template-columns: 1fr;
  }

  .id-photos-container {
    flex-direction: column;
    gap: 1.5rem;
  }

  .id-photo-item {
    width: 100%;
    max-width: 200px;
    margin: 0 auto;
  }
}
</style>