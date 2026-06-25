<template>
  <div class="products-page">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1 class="page-title">商品管理</h1>
      <p class="page-description">管理所有商家的商品信息</p>
    </div>

    <!-- 筛选栏 -->
    <div class="filter-bar">
      <div class="filter-group">
        <!-- 商家筛选 -->
        <div class="filter-item store-filter-item">
          <label for="store-select" class="filter-label">商家:</label>
          <el-select
            id="store-select"
            v-model="filters.storeId"
            filterable
            clearable
            remote
            reserve-keyword
            placeholder="搜索商家名称"
            :remote-method="searchStores"
            :loading="storeLoading"
            class="store-select"
            @change="handleSearch"
          >
            <el-option
              v-for="store in storeOptions"
              :key="store.id"
              :label="store.name"
              :value="store.id"
            />
          </el-select>
        </div>

        <!-- 商品状态 -->
        <div class="filter-item">
          <label for="status-select" class="filter-label">状态:</label>
          <select
            id="status-select"
            v-model="filters.isActive"
            class="filter-select"
            @change="handleSearch"
          >
            <option :value="undefined">全部状态</option>
            <option :value="1">上架</option>
            <option :value="0">下架</option>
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
            placeholder="搜索商品标题"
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

    <!-- 商品列表 -->
    <div class="content-main">
      <div class="content-wrapper">
        <div class="products-table-wrapper">
          <div class="table-scroll-container" :style="{ maxHeight: tableMaxHeight + 'px' }">
            <table class="products-table">
              <thead>
                <tr>
                  <th class="col-image">商品图片</th>
                  <th>商品标题</th>
                  <th>商家名称</th>
                  <th>价格</th>
                  <th>状态</th>
                  <th>创建时间</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-if="loading">
                  <td colspan="7" class="loading-cell">
                    <div class="loading-spinner"></div>
                    加载中...
                  </td>
                </tr>
                <tr v-else-if="products.length === 0">
                  <td colspan="7" class="empty-cell">
                    暂无商品数据
                  </td>
                </tr>
                <tr v-for="product in products" :key="product.id">
                  <td>
                    <div class="product-image-cell">
                      <img
                        v-if="product.imageUrl"
                        :src="product.imageUrl"
                        :alt="product.title"
                        class="product-image"
                        @error="handleImageError($event)"
                      />
                      <div v-else class="no-image">暂无图片</div>
                    </div>
                  </td>
                  <td class="product-title-cell">
                    <span class="product-title" :title="product.title">
                      {{ product.title }}
                    </span>
                  </td>
                  <td>
                    <span class="store-name">{{ product.storeName || '-' }}</span>
                  </td>
                  <td>
                    <span class="price">¥{{ formatPrice(product.basePrice) }}</span>
                  </td>
                  <td>
                    <span
                      class="status-badge"
                      :class="product.isActive === 1 ? 'status-active' : 'status-inactive'"
                    >
                      {{ product.isActive === 1 ? '上架' : '下架' }}
                    </span>
                  </td>
                  <td>{{ formatDate(product.createdAt) }}</td>
                  <td>
                    <div class="action-buttons">
                      <button
                        class="btn btn-sm btn-info"
                        @click="viewProductDetail(product)"
                      >
                        查看
                      </button>
                      <button
                        class="btn btn-sm"
                        :class="product.isActive === 1 ? 'btn-warning' : 'btn-success'"
                        @click="toggleProductStatus(product)"
                      >
                        {{ product.isActive === 1 ? '下架' : '上架' }}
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

    <!-- 商品详情模态框 -->
    <Modal
      v-model:visible="detailVisible"
      title="商品详情"
      :width="800"
      height="80vh"
      :closable="true"
      :mask-closable="true"
      :show-footer="false"
      @cancel="closeDetail"
    >
      <div v-if="selectedProduct" class="product-detail">
        <!-- 商品图片轮播 -->
        <div class="detail-images">
          <div v-if="selectedProduct.images && selectedProduct.images.length > 0" class="image-carousel">
            <el-carousel trigger="click" height="300px" :interval="5000" arrow="always">
              <el-carousel-item v-for="(img, index) in selectedProduct.images" :key="img.id || index">
                <img :src="img.url" :alt="selectedProduct.title" class="carousel-image" />
              </el-carousel-item>
            </el-carousel>
          </div>
          <div v-else class="no-detail-image">暂无商品图片</div>
        </div>

        <!-- 商品信息 -->
        <div class="detail-info">
          <div class="detail-row">
            <span class="detail-label">商品标题:</span>
            <span class="detail-value">{{ selectedProduct.title }}</span>
          </div>
          <div v-if="selectedProduct.subtitle" class="detail-row">
            <span class="detail-label">副标题:</span>
            <span class="detail-value">{{ selectedProduct.subtitle }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">商家:</span>
            <span class="detail-value">{{ selectedProduct.storeName || '-' }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">价格:</span>
            <span class="detail-value price">¥{{ formatPrice(selectedProduct.basePrice) }}</span>
          </div>
          <div v-if="selectedProduct.sales" class="detail-row">
            <span class="detail-label">销量:</span>
            <span class="detail-value">{{ selectedProduct.sales }}</span>
          </div>
          <div v-if="selectedProduct.brand" class="detail-row">
            <span class="detail-label">品牌:</span>
            <span class="detail-value">{{ selectedProduct.brand }}</span>
          </div>
          <div class="detail-row">
            <span class="detail-label">状态:</span>
            <span
              class="status-badge"
              :class="selectedProduct.isActive === 1 ? 'status-active' : 'status-inactive'"
            >
              {{ selectedProduct.isActive === 1 ? '上架' : '下架' }}
            </span>
          </div>
          <div class="detail-row">
            <span class="detail-label">创建时间:</span>
            <span class="detail-value">{{ formatDateTime(selectedProduct.createdAt) }}</span>
          </div>
          <div v-if="selectedProduct.description" class="detail-row detail-description">
            <span class="detail-label">商品描述:</span>
            <div class="detail-value" v-html="selectedProduct.description"></div>
          </div>
        </div>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { message } from 'ant-design-vue'
import {
  getProducts,
  getStoresForSelect,
  getProductDetail,
  updateProductStatus,
  type Product,
  type StoreOption
} from '../api/products'
import PaginationControls from '../components/PaginationControls.vue'
import Modal from '../components/Modal.vue'

// 类型定义
interface Filters {
  storeId?: number
  isActive?: number
  keyword?: string
}

interface PaginationState {
  current: number
  size: number
  total: number
}

// 响应式数据
const loading = ref(false)
const products = ref<Product[]>([])
const storeLoading = ref(false)
const storeOptions = ref<StoreOption[]>([])
const detailVisible = ref(false)
const selectedProduct = ref<Product | null>(null)

// 筛选条件
const filters = reactive<Filters>({
  storeId: undefined,
  isActive: undefined,
  keyword: ''
})

// 分页状态
const pagination = reactive<PaginationState>({
  current: 1,
  size: 10,
  total: 0
})

// 表格最大高度（视口高度减去头部、筛选栏和分页的高度）
const tableMaxHeight = computed(() => {
  return window.innerHeight - 380
})

// 搜索商家（远程搜索）
const searchStores = async (keyword: string) => {
  if (!keyword) {
    storeOptions.value = []
    return
  }

  storeLoading.value = true
  try {
    storeOptions.value = await getStoresForSelect(keyword)
  } catch (error) {
    console.error('搜索商家失败:', error)
  } finally {
    storeLoading.value = false
  }
}

// 加载商品列表
const loadProducts = async () => {
  loading.value = true
  try {
    const params = {
      page: pagination.current - 1,
      size: pagination.size,
      storeId: filters.storeId,
      keyword: filters.keyword || undefined,
      isActive: filters.isActive
    }

    const response = await getProducts(params)

    products.value = response.data || []
    pagination.total = response.total || 0
  } catch (error: any) {
    console.error('加载商品列表失败:', error)
    message.error('加载商品列表失败: ' + (error.response?.data?.message || error.message))
  } finally {
    loading.value = false
  }
}

const handleSearch = () => {
  pagination.current = 1
  loadProducts()
}

const handlePageChange = (page: number) => {
  pagination.current = page
  loadProducts()
}

const handlePageSizeChange = (size: number) => {
  pagination.size = size
  pagination.current = 1
  loadProducts()
}

const handleReset = () => {
  filters.storeId = undefined
  filters.isActive = undefined
  filters.keyword = ''
  storeOptions.value = []
  pagination.current = 1
  loadProducts()
}

// 查看商品详情
const viewProductDetail = async (product: Product) => {
  try {
    const detail = await getProductDetail(product.id)
    selectedProduct.value = detail
    detailVisible.value = true
  } catch (error: any) {
    console.error('获取商品详情失败:', error)
    message.error('获取商品详情失败: ' + (error.response?.data?.message || error.message))
  }
}

const closeDetail = () => {
  detailVisible.value = false
  selectedProduct.value = null
}

// 图片加载失败处理
const handleImageError = (event: Event) => {
  const img = event.target as HTMLImageElement
  img.style.display = 'none'
}

// 切换商品状态（上架/下架）
const toggleProductStatus = async (product: Product) => {
  const newStatus = product.isActive === 1 ? 0 : 1
  const action = newStatus === 1 ? '上架' : '下架'

  try {
    await updateProductStatus(product.id, newStatus)
    message.success(`商品${action}成功`)
    loadProducts()
  } catch (error: any) {
    console.error(`商品${action}失败:`, error)
    message.error(`商品${action}失败: ` + (error.response?.data?.message || error.message))
  }
}

// 格式化价格
const formatPrice = (price: number): string => {
  if (!price) return '0.00'
  return (price / 100).toFixed(2)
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

// 生命周期
onMounted(() => {
  loadProducts()
})
</script>

<style scoped>
.products-page {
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

.filter-item.store-filter-item {
  min-width: 250px;
}

.store-select {
  width: 100%;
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

.products-table-wrapper {
  background: white;
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
  overflow: hidden;
}

.table-scroll-container {
  overflow-y: auto;
  overflow-x: auto;
}

.products-table {
  width: 100%;
  border-collapse: collapse;
  background: white;
}

.products-table th,
.products-table td {
  padding: 12px 16px;
  text-align: left;
  border-bottom: 1px solid #e9ecef;
  vertical-align: middle;
}

.products-table th {
  background: #f8f9fa;
  font-weight: 600;
  color: #495057;
  font-size: 14px;
}

.products-table th.col-image {
  width: 100px;
}

.products-table tbody tr:hover {
  background: #f8f9fa;
}

.product-image-cell {
  width: 60px;
  height: 60px;
  border-radius: 4px;
  overflow: hidden;
  background: #f8f9fa;
}

.product-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.no-image {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  color: #999;
}

.product-title-cell {
  max-width: 200px;
}

.product-title {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.store-name {
  color: #6b7280;
}

.price {
  font-weight: 500;
  color: #dc3545;
}

.status-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 500;
}

.status-active {
  background: #d4edda;
  color: #155724;
}

.status-inactive {
  background: #f8d7da;
  color: #721c24;
}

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

.btn-success {
  background: #28a745;
  color: white;
  border-color: #28a745;
}

.btn-success:hover {
  background: #218838;
  border-color: #1e7e34;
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

.btn-info {
  background: #17a2b8;
  color: white;
  border-color: #17a2b8;
}

.btn-info:hover {
  background: #138496;
  border-color: #117a8b;
}

.action-buttons {
  display: flex;
  gap: 8px;
}

/* 商品详情模态框样式 */
.product-detail {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.detail-images {
  width: 100%;
}

.image-carousel {
  border-radius: 8px;
  overflow: hidden;
}

.carousel-image {
  width: 100%;
  height: 100%;
  object-fit: contain;
  background: #f8f9fa;
}

.no-detail-image {
  width: 100%;
  height: 300px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f8f9fa;
  border-radius: 8px;
  color: #999;
}

.detail-info {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.detail-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.detail-label {
  min-width: 80px;
  font-weight: 500;
  color: #495057;
}

.detail-value {
  flex: 1;
  color: #212529;
}

.detail-description .detail-value {
  max-height: 200px;
  overflow-y: auto;
  padding: 8px;
  background: #f8f9fa;
  border-radius: 4px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .products-page {
    padding: 16px;
  }

  .filter-group {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-item.search-item,
  .filter-item.store-filter-item {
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
}
</style>
