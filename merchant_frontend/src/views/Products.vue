<template>
  <div class="products">
    <el-card>
      <template #header>
        <div class="card-header">
          <div class="header-content">
            <span>商品管理</span>
            <div class="product-count">
              <el-tag type="info" size="small">
                {{ totalProducts }}/80
              </el-tag>
              <span class="count-text">个商品</span>
            </div>
          </div>
          <el-button type="primary" @click="createDialogVisible = true" :disabled="totalProducts >= 80">
            <el-icon><Plus /></el-icon>
            添加商品
          </el-button>
        </div>
      </template>

      <!-- 筛选器 -->
      <div class="filters">
        <el-form :inline="true" :model="filters">
          <el-form-item label="分类">
            <el-cascader
              v-model="filters.category_id"
              placeholder="选择分类"
              :options="categoryCascaderOptions"
              :props="{ value: 'value', label: 'label', children: 'children' }"
              filterable
              clearable
              style="width: 300px"
              @change="handleFilterChange"
            />
          </el-form-item>

          <el-form-item label="状态">
            <el-select
              v-model="filters.status"
              placeholder="全部"
              clearable
              @change="handleFilterChange"
              style="min-width:140px"
            >
              <el-option label="全部" :value="null" />
              <el-option label="上架" :value="1" />
              <el-option label="下架" :value="0" />
            </el-select>
          </el-form-item>

          <el-form-item label="关键词">
            <el-input
              v-model="filters.keyword"
              placeholder="商品标题"
              clearable
              @input="handleFilterChange"
            />
          </el-form-item>

        </el-form>

        <!-- 排序选项 - 第二行 -->
        <el-form :inline="true" :model="filters" class="sort-filters">
          <el-form-item label="价格排序">
            <el-select
              v-model="filters.sortField"
              placeholder="选择排序"
              clearable
              @change="handleProductSortChange"
              style="min-width:120px"
            >
              <el-option label="默认" value="" />
              <el-option label="价格升序" value="price_asc" />
              <el-option label="价格降序" value="price_desc" />
            </el-select>
          </el-form-item>

          <el-form-item label="时间排序">
            <el-select
              v-model="filters.sortOrder"
              placeholder="选择排序"
              clearable
              @change="handleProductSortChange"
              style="min-width:140px"
            >
              <el-option label="默认" value="" />
              <el-option label="创建时间升序" value="created_at_asc" />
              <el-option label="创建时间降序" value="created_at_desc" />
            </el-select>
          </el-form-item>
        </el-form>
      </div>

      <!-- 商品列表 -->
      <el-table
        :data="products"
        style="width: 100%"
        height="480"
        :loading="loading"
        :row-class-name="rowClassName"
        empty-text="暂无商品数据"
        stripe
      >
        <el-table-column label="商品信息" width="300">
          <template #default="scope">
            <div class="product-info">
              <img
                :src="(scope.row.images && scope.row.images.length > 0) ? scope.row.images[0].url : placeholderDataUrl"
                :class="['product-image', !(scope.row.images && scope.row.images.length) ? 'placeholder' : '']"
                alt="商品图片"
                @click.stop="(scope.row.images && scope.row.images.length) ? openImagePreview(scope.row.images[0].url) : null"
              />
              <div class="product-details">
                <div class="product-title">{{ scope.row.title }}</div>
                <div class="product-subtitle">{{ scope.row.subtitle }}</div>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="category_name" label="分类" width="120">
          <template #default="scope">
            <el-tag>{{ scope.row.category_name || '未分类' }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column prop="minPrice" label="价格" width="120">
          <template #default="scope">
            <span class="price">¥{{ displayProductPrice(scope.row).toFixed(2) }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="skuCount" label="SKU数量" width="100">
          <template #default="scope">
            <el-tag type="info">{{ scope.row.skuCount }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column prop="createdAt" label="创建时间" width="160">
          <template #default="scope">
            {{ formatDate(scope.row.createdAt) }}
          </template>
        </el-table-column>

        <el-table-column label="操作" width="340">
          <template #default="scope">
            <div class="action-buttons" :class="{ 'product-disabled-row': scope.row.isActive === 0 }">
              <el-button size="small" @click="viewProduct(scope.row)">
                查看
              </el-button>
              <el-button size="small" type="primary" @click="editProduct(scope.row)">
                编辑
              </el-button>
              <el-button size="small" type="success" @click="manageSkus(scope.row)">
                SKU
              </el-button>
              <el-button
                size="small"
                :type="scope.row.isActive === 1 ? 'danger' : 'primary'"
                @click="toggleProductActive(scope.row)"
              >
                {{ scope.row.isActive === 1 ? '下架' : '上架' }}
              </el-button>
              <el-button size="small" type="danger" @click="deleteProductPermanent(scope.row)">
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <div class="pagination">
        <el-pagination
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="handleSizeChange"
          @current-change="handleCurrentChange"
        />
      </div>
    </el-card>

    <!-- 创建/编辑商品对话框 -->
    <el-dialog
      v-model="createDialogVisible"
      :title="isEditing ? '编辑商品' : '创建商品'"
      width="600px"
      @close="resetCreateForm"
    >
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-width="80px"
      >
        <el-form-item label="商品标题" prop="title">
          <el-input
            v-model="createForm.title"
            placeholder="请输入商品标题"
            maxlength="15"
            show-word-limit
          />
        </el-form-item>

        <el-form-item label="副标题" prop="subtitle">
          <el-input
            v-model="createForm.subtitle"
            placeholder="请输入副标题（可选）"
            maxlength="15"
            show-word-limit
          />
        </el-form-item>

        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="分类" prop="category_id">
              <el-cascader
                v-model="createForm.category_id"
                placeholder="选择分类"
                :options="categoryCascaderOptions"
                :props="{ value: 'value', label: 'label', children: 'children' }"
                filterable
                clearable
                style="width: 100%"
                @change="handleCategoryChange"
              />
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="品牌" prop="brand">
              <el-input
                v-model="createForm.brand"
                placeholder="请输入品牌（可选）"
                maxlength="50"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="基准价格" prop="basePrice">
          <el-input-number
            v-model="createForm.basePrice"
            :precision="2"
            :min="0"
            :max="999999.99"
            controls-position="right"
            style="width: 200px"
          />
        </el-form-item>

        <el-form-item label="商品描述" prop="description">
          <el-input
            v-model="createForm.description"
            type="textarea"
            :rows="4"
            placeholder="请输入商品详细描述"
            maxlength="30"
            show-word-limit
          />
        </el-form-item>

        <!-- 商品图片上传（仅在编辑模式显示） -->
        <div v-if="isEditing" class="product-images-upload">
          <el-form-item label="商品图片">
            <div class="upload-section">
              <div>
                <!-- 自定义上传区域：统一使用自定义渲染，无论数量（<=5）都显示相同布局 -->
                <input ref="fileInputRef" type="file" accept="image/*" multiple style="display:none" @change="onFilesSelected" />
                <div class="product-image-uploader custom-uploader">
                  <div class="custom-upload-list">
                    <div
                      v-for="(file, idx) in productImages"
                      :key="file.id || file.url || idx"
                      class="image-item"
                      :class="{ 'drag-over': idx === dragOverIndex, dragging: idx === draggedIndex }"
                      draggable="true"
                      @dragstart="startDrag(idx)"
                      @dragover="handleDragOver($event, idx)"
                      @dragend="handleDragEnd"
                      @drop="handleDragEnd"
                    >
                      <el-button
                        class="image-delete-top"
                        type="danger"
                        circle
                        size="small"
                        @click.stop="confirmDeleteImage(file)"
                      >
                        <el-icon><Delete /></el-icon>
                      </el-button>
                      <img :src="file.url" class="upload-image-preview" @click.stop="openImagePreview(file.url)" />
                      <div class="image-actions">
                        <el-icon class="drag-handle">
                          <Rank />
                        </el-icon>
                      </div>
                    </div>

                    <!-- 上传触发卡片（不足 5 张时显示） -->
                    <div
                      v-if="productImages.length < 5"
                      class="image-item upload-card"
                      @click="triggerFileSelect"
                      role="button"
                    >
                      <div class="upload-inner">
                        <el-icon><Plus /></el-icon>
                        <div class="el-upload__text">上传图片</div>
                      </div>
                    </div>
                  </div>

                  <div v-if="productImages.length >= 5" class="upload-tips">
                    <p>图片已达上限（最多5张）</p>
                  </div>
                </div>
              </div>
            </div>
          </el-form-item>
        </div>

        <!-- 图片上传提示（仅在创建模式显示） -->
        <el-alert
          v-if="!isEditing"
          title="图片上传提示"
          description="商品基本信息创建后，请进入编辑页面上传商品图片。"
          type="info"
          show-icon
          :closable="false"
          style="margin-bottom: 20px;"
        />
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="createDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="creating" @click="handleCreateProduct">
            {{ isEditing ? '更新' : '创建' }}
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- 查看商品详情对话框 -->
    <el-dialog
      v-model="viewDialogVisible"
      title="商品详情"
      width="700px"
      @close="currentViewProduct = null"
    >
      <div v-if="currentViewProduct" class="product-detail">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="商品标题" :span="2">
            {{ currentViewProduct.title }}
          </el-descriptions-item>
          <el-descriptions-item label="副标题">
            {{ currentViewProduct.subtitle || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="分类">
            {{ currentViewProduct.category_name || '未分类' }}
          </el-descriptions-item>
          <el-descriptions-item label="品牌">
            {{ currentViewProduct.brand || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="基准价格">
            ¥{{ currentViewProduct.basePrice?.toFixed(2) }}
          </el-descriptions-item>
          <el-descriptions-item label="SKU数量">
            {{ currentViewProduct.skuCount }}
          </el-descriptions-item>
          <el-descriptions-item label="商品描述" :span="2">
            {{ currentViewProduct.description || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="创建时间" :span="2">
            {{ formatDate(currentViewProduct.createdAt) }}
          </el-descriptions-item>
        </el-descriptions>

        <!-- 商品图片 -->
        <div class="product-images-section" v-if="currentViewProduct.images && currentViewProduct.images.length > 0">
          <h4>商品图片</h4>
          <div class="product-images">
            <img
              v-for="image in currentViewProduct.images"
              :key="image.url"
              :src="image.url"
              class="product-detail-image"
              alt="商品图片"
              @click.stop="openImagePreview(image.url)"
            />
          </div>
        </div>

        <!-- SKU信息 -->
        <div class="product-skus-section" v-if="currentViewProduct.skus && currentViewProduct.skus.length > 0">
          <h4>SKU信息</h4>
          <el-table :data="currentViewProduct.skus" style="width: 100%">
          <el-table-column prop="attrs" label="规格属性">
            <template #default="scope">
              <div v-if="scope.row.attrs">
                <el-tooltip :content="scope.row.attrs" placement="top">
                  <div class="sku-attrs two-line-ellipsis">{{ scope.row.attrs }}</div>
                </el-tooltip>
              </div>
              <div v-else>-</div>
            </template>
          </el-table-column>
            <el-table-column prop="price" label="价格">
              <template #default="scope">
                ¥{{ scope.row.price.toFixed(2) }}
              </template>
            </el-table-column>
            <el-table-column prop="marketPrice" label="市场价">
              <template #default="scope">
                <span v-if="scope.row.marketPrice">¥{{ scope.row.marketPrice.toFixed(2) }}</span>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </el-dialog>

    <!-- 自定义图片查看覆盖层（替换 Element Plus el-dialog 防止被遮盖） -->
    <div
      v-if="imagePreviewVisible"
      class="image-overlay"
      role="dialog"
      aria-modal="true"
      @keydown.esc.prevent="closeImagePreview"
      tabindex="0"
    >
      <div class="overlay-topbar">
        <div class="viewer-title">图片预览</div>
        <div class="viewer-controls">
          <el-button size="small" @click="zoomOut" circle>-</el-button>
          <el-button size="small" @click="zoomIn" circle>+</el-button>
          <el-button size="small" @click="fitImage" circle>适应</el-button>
          <el-button size="small" type="danger" @click="closeImagePreview" circle>关闭</el-button>
        </div>
      </div>

      <div
        class="overlay-stage"
        @wheel.prevent="onViewerWheel"
        @mousedown.prevent="onViewerMouseDown"
        @mousemove.prevent="onViewerMouseMove"
        @mouseup.prevent="onViewerMouseUp"
        @mouseleave.prevent="onViewerMouseUp"
        @dblclick.prevent="resetView"
      >
        <img
          :src="previewImageUrl"
          class="viewer-image"
          :style="viewerImageStyle"
          alt="预览图片"
          draggable="false"
        />
      </div>
    </div>

    <!-- SKU 管理对话框 -->
    <el-dialog
      v-model="skuDialogVisible"
      :title="`SKU管理 - ${currentProduct?.title}`"
      width="800px"
      @close="currentProduct = null"
    >
      <div class="sku-management">
        <div class="sku-header">
          <el-button type="primary" @click="addSku">
            <el-icon><Plus /></el-icon>
            添加SKU
          </el-button>
        </div>

        <el-table
          :data="productSkus"
          style="width: 100%"
          :loading="skuLoading"
          empty-text="暂无SKU数据"
        >

          <el-table-column prop="attrs" label="规格属性" width="150">
            <template #default="scope">
              <div v-if="scope.row.attrs">
                <el-tooltip :content="scope.row.attrs" placement="top">
                  <div class="sku-attrs two-line-ellipsis">{{ scope.row.attrs }}</div>
                </el-tooltip>
              </div>
              <div v-else>-</div>
            </template>
          </el-table-column>

          <el-table-column prop="price" label="价格" width="100">
            <template #default="scope">
              <span class="price">¥{{ scope.row.price.toFixed(2) }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="marketPrice" label="市场价" width="100">
            <template #default="scope">
              <span v-if="scope.row.marketPrice" class="market-price">¥{{ scope.row.marketPrice.toFixed(2) }}</span>
              <span v-else>-</span>
            </template>
          </el-table-column>

          <el-table-column prop="createdAt" label="创建时间" width="160">
            <template #default="scope">
              {{ formatDate(scope.row.createdAt) }}
            </template>
          </el-table-column>

          <el-table-column label="操作" width="160" class-name="sku-action-cell">
            <template #default="scope">
              <el-button size="small" @click="editSku(scope.row)">
                编辑
              </el-button>
              <el-button size="small" type="danger" @click="deleteSku(scope.row)">
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="skuDialogVisible = false">关闭</el-button>
        </span>
      </template>
    </el-dialog>

    <!-- SKU 编辑对话框 -->
    <el-dialog
      v-model="skuFormVisible"
      :title="editingSku ? '编辑SKU' : '添加SKU'"
      width="500px"
      @close="editingSku = null"
    >
      <el-form
        ref="skuFormRef"
        :model="skuForm"
        :rules="skuRules"
        label-width="80px"
      >

        <el-form-item label="规格属性" prop="attrs">
          <el-input
            v-model="skuForm.attrs"
            placeholder="例如：颜色:红色,尺寸:M"
            maxlength="100"
            show-word-limit
          />
          <div class="char-count">{{ (skuForm.attrs || '').length }}/100</div>
        </el-form-item>

        <el-form-item label="价格" prop="price">
          <el-input-number
            v-model="skuForm.price"
            :precision="2"
            :min="0"
            :max="999999.99"
            controls-position="right"
            style="width: 200px"
          />
        </el-form-item>

        <el-form-item label="市场价" prop="marketPrice">
          <el-input-number
            v-model="skuForm.marketPrice"
            :precision="2"
            :min="0"
            :max="999999.99"
            controls-position="right"
            style="width: 200px"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="skuFormVisible = false">取消</el-button>
          <el-button type="primary" @click="saveSku">
            {{ editingSku ? '更新' : '添加' }}
          </el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Rank, Delete } from '@element-plus/icons-vue'
import { productApi, type Product, type ProductSku, type ProductDetail } from '../api/product'
import { categoryApi, type Category, type CategoryOption } from '../api/category'

const products = ref<Product[]>([])
const categories = ref<Category[]>([])
const categoryOptions = ref<CategoryOption[]>([]) // 统一的分类选项（店铺分类 + 管理员分类）
const allAdminCategories = ref<AdminCategory[]>([]) // 所有的管理员分类
const categoryCascaderOptions = ref<any[]>([]) // 级联选择器的选项数据

const loading = ref(false)
const createDialogVisible = ref(false)
const creating = ref(false)
const isEditing = ref(false)
const createFormRef = ref()
const skuFormRef = ref()

// SKU 管理相关状态
const skuDialogVisible = ref(false)
const skuLoading = ref(false)
const currentProduct = ref<Product | null>(null)
const productSkus = ref<ProductSku[]>([])
const skuFormVisible = ref(false)
const editingSku = ref<ProductSku | null>(null)

// 查看商品详情相关状态
const viewDialogVisible = ref(false)
const currentViewProduct = ref<ProductDetail | null>(null)
const viewLoading = ref(false)
const editingProductId = ref<number | null>(null)

// 商品图片上传相关状态
const productImages = ref<any[]>([])
const uploadRef = ref()
const fileInputRef = ref<HTMLInputElement | null>(null)
const imageUploading = ref(false)
const draggedIndex = ref(-1)
const dragOverIndex = ref(-1)
const dragProcessing = ref(false)

// 图片预览弹窗相关
const imagePreviewVisible = ref(false)
const previewImageUrl = ref('')
// 查看器状态
const viewerZoom = ref(1)
const viewerMinZoom = 0.5
const viewerMaxZoom = 3
const viewerTranslateX = ref(0)
const viewerTranslateY = ref(0)
const viewerDragging = ref(false)
const viewerLast = { x: 0, y: 0 }

const viewerImageStyle = computed(() => {
  return {
    transform: `translate(${viewerTranslateX.value}px, ${viewerTranslateY.value}px) scale(${viewerZoom.value})`,
    transition: viewerDragging.value ? 'none' : 'transform 0.12s',
    cursor: viewerDragging.value ? 'grabbing' : (viewerZoom.value > 1 ? 'grab' : 'zoom-in')
  }
})

const openImagePreview = (url: string) => {
  console.log('openImagePreview called, url=', url)
  previewImageUrl.value = url
  // reset view
  viewerZoom.value = 1
  viewerTranslateX.value = 0
  viewerTranslateY.value = 0
  imagePreviewVisible.value = true
}

// 占位图（SVG data URL）
const placeholderDataUrl = "data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='120' height='120'><rect fill='%23f5f7f9' width='100%' height='100%'/><text x='50%' y='50%' font-size='14' fill='%23909999' text-anchor='middle' dominant-baseline='middle'>无图</text></svg>"

const closeImagePreview = () => {
  imagePreviewVisible.value = false
  previewImageUrl.value = ''
  viewerZoom.value = 1
  viewerTranslateX.value = 0
  viewerTranslateY.value = 0
}

const zoomIn = () => {
  viewerZoom.value = Math.min(viewerMaxZoom, +(viewerZoom.value + 0.25).toFixed(2))
}
const zoomOut = () => {
  viewerZoom.value = Math.max(viewerMinZoom, +(viewerZoom.value - 0.25).toFixed(2))
}
const fitImage = () => {
  viewerZoom.value = 1
  viewerTranslateX.value = 0
  viewerTranslateY.value = 0
}

const onViewerWheel = (event: WheelEvent) => {
  const delta = event.deltaY || event.detail
  if (delta > 0) {
    zoomOut()
  } else {
    zoomIn()
  }
}

const onViewerMouseDown = (event: MouseEvent) => {
  if (viewerZoom.value <= 1) return
  viewerDragging.value = true
  viewerLast.x = event.clientX
  viewerLast.y = event.clientY
}

const onViewerMouseMove = (event: MouseEvent) => {
  if (!viewerDragging.value) return
  const dx = event.clientX - viewerLast.x
  const dy = event.clientY - viewerLast.y
  viewerTranslateX.value += dx
  viewerTranslateY.value += dy
  viewerLast.x = event.clientX
  viewerLast.y = event.clientY
}

const onViewerMouseUp = () => {
  viewerDragging.value = false
}

const resetView = () => {
  viewerZoom.value = 1
  viewerTranslateX.value = 0
  viewerTranslateY.value = 0
}

const rowClassName = (row: any) => {
  if (!row) return ''
  return row.isActive === 0 ? 'product-disabled-row' : ''
}

// 分页
const currentPage = ref(1)
const pageSize = ref(10)
const total = ref(0)
const totalProducts = ref(0)

// 筛选
const filters = reactive({
  category_id: [] as (number | string)[],
  keyword: '',
  status: null as number | null,
  sortField: '' as string,
  sortOrder: '' as string
})

const createForm = reactive({
  title: '',
  subtitle: '',
  category_id: [] as (number | string)[], // 级联选择器的值格式：[parentValue, childValue]
  brand: '',
  basePrice: 0,
  description: ''
})

const skuForm = reactive({
  attrs: '',
  price: 0,
  marketPrice: undefined as number | undefined
})

const createRules = {
  title: [
    { required: true, message: '请输入商品标题', trigger: 'blur' },
    { min: 1, max: 15, message: '标题长度应在1-15个字符之间', trigger: 'blur' }
  ],
  subtitle: [
    { max: 15, message: '副标题长度不能超过15个字符', trigger: 'blur' }
  ],
  category_id: [
    { required: true, message: '请选择商品分类', trigger: 'change' }
  ],
  basePrice: [
    { required: true, message: '请输入基准价格', trigger: 'blur' },
    { type: 'number', min: 0, message: '价格不能小于0', trigger: 'blur' }
  ],
  description: [
    { max: 30, message: '描述长度不能超过30个字符', trigger: 'blur' }
  ]
}

const skuRules = {
  attrs: [
    { max: 100, message: '规格属性长度不能超过100个字符', trigger: 'blur' }
  ],
  price: [
    { required: true, message: '请输入价格', trigger: 'blur' },
    { type: 'number', min: 0, message: '价格不能小于0', trigger: 'blur' }
  ],
  marketPrice: [
    { required: true, message: '请输入市场价', trigger: 'blur' },
    { type: 'number', min: 0, message: '市场价不能小于0', trigger: 'blur' }
  ]
}

const formatDate = (dateString: string) => {
  if (!dateString) return '-'
  return new Date(dateString).toLocaleString('zh-CN')
}

// 处理分类选择变化
const handleCategoryChange = async (value: (number | string)[]) => {
  if (!value || value.length !== 2) return

  const [parentValue, childValue] = value

  if (parentValue === 'admin' && typeof childValue === 'string' && childValue.startsWith('admin-')) {
    // 选择管理员分类
    const adminCategoryId = parseInt(childValue.replace('admin-', ''))

    // 检查是否已经选择该管理员分类
    let existingMapping = categoryOptions.value.find(opt =>
      opt.type === 'admin' && opt.adminCategory?.id === adminCategoryId
    )?.mapping

    if (!existingMapping) {
      // 如果还没有选择该管理员分类，自动选择它
      try {
        // 先检查是否已经被选择（避免重复选择）
        const checkResponse = await categoryApi.getStoreAdminCategoryMappings()
        const alreadySelected = checkResponse.mappings.some((mapping: any) =>
          mapping.bkCategoryId === adminCategoryId
        )

        if (!alreadySelected) {
          await categoryApi.selectAdminCategory(adminCategoryId)
        }

        // 重新加载统一的分类选项（用于更新已选择的分类）
        const unifiedResponse = await categoryApi.getUnifiedCategoryOptions()
        categoryOptions.value = unifiedResponse.options
      } catch (error: any) {
        console.error('选择系统分类失败:', error)
        ElMessage.error(error.response?.data?.error || '选择系统分类失败')
        // 清除选择
        createForm.category_id = []
      }
    }
  }
}

const resetCreateForm = () => {
  createForm.title = ''
  createForm.subtitle = ''
  createForm.category_id = []
  createForm.brand = ''
  createForm.basePrice = 0
  createForm.description = ''
  isEditing.value = false
  editingProductId.value = null
  productImages.value = []
}

const loadProducts = async () => {
  loading.value = true
  try {
    const params: any = {
      page: currentPage.value - 1,
      size: pageSize.value
    }

    // 处理级联选择器的分类筛选
    if (Array.isArray(filters.category_id) && filters.category_id.length === 2) {
      const [parentValue, childValue] = filters.category_id

      if (parentValue === 'store') {
        // 店铺分类：直接传递ID，并指定分类类型
        params.category_id = childValue as number
        params.category_type = 'store'
      } else if (parentValue === 'admin' && typeof childValue === 'string' && childValue.startsWith('admin-')) {
        // 系统分类：传递系统分类ID（去除前缀），并指定分类类型
        params.category_id = parseInt(childValue.replace('admin-', ''))
        params.category_type = 'admin'
      }
    }
    if (filters.keyword) params.keyword = filters.keyword
    if (filters.status != null) {
      params.is_active = filters.status
    }

    // 处理排序参数
    if (filters.sortField) {
      if (filters.sortField === 'price_asc') {
        params.sort_field = 'price'
        params.sort_order = 'asc'
      } else if (filters.sortField === 'price_desc') {
        params.sort_field = 'price'
        params.sort_order = 'desc'
      }
    }

    if (filters.sortOrder) {
      if (filters.sortOrder === 'created_at_asc') {
        params.sort_field = 'created_at'
        params.sort_order = 'asc'
      } else if (filters.sortOrder === 'created_at_desc') {
        params.sort_field = 'created_at'
        params.sort_order = 'desc'
      }
    }

    const response = await productApi.getProducts(params)
    products.value = response.products
    total.value = response.total
    // Ensure list shows SKU price when available: compute display price per item and store into minPrice
    try {
      products.value = products.value.map((p: any) => {
        const display = displayProductPrice(p)
        return { ...p, minPrice: display }
      })
    } catch (e) {
      // ignore
    }
    // 获取商品总数（用于计数显示）
    try {
      const totalResponse = await productApi.getProducts({ page: 0, size: 1 })
      totalProducts.value = totalResponse.total
    } catch (error) {
      // 如果获取总数失败，使用当前已知的最大值
      totalProducts.value = Math.max(totalProducts.value, response.total)
    }
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '加载商品失败')
  } finally {
    loading.value = false
  }
}

// 计算在列表中显示的商品价格：如果存在 SKU 则显示第一个 SKU 的价格，否则显示 basePrice，再 fallback 到 minPrice 或 0
const displayProductPrice = (product: any): number => {
  try {
    if (product && product.skus && Array.isArray(product.skus) && product.skus.length > 0) {
      const p = product.skus[0].price
      return typeof p === 'number' ? p : Number(p || 0)
    }
    if (product && product.basePrice !== undefined && product.basePrice !== null) {
      return typeof product.basePrice === 'number' ? product.basePrice : Number(product.basePrice || 0)
    }
    if (product && product.minPrice !== undefined && product.minPrice !== null) {
      return typeof product.minPrice === 'number' ? product.minPrice : Number(product.minPrice || 0)
    }
  } catch (e) {
    // ignore and fallback
  }
  return 0
}

const loadCategories = async () => {
  try {
    // 同时加载所有分类数据
    const [storeCategoriesResponse, unifiedResponse, adminCategoriesResponse] = await Promise.all([
      categoryApi.getCategories(), // 店铺分类（用于筛选）
      categoryApi.getUnifiedCategoryOptions(), // 统一的分类选项（用于筛选显示）
      categoryApi.getAdminCategories() // 所有的管理员分类（用于级联选择器）
    ])

    categories.value = storeCategoriesResponse.categories
    categoryOptions.value = unifiedResponse.options
    allAdminCategories.value = adminCategoriesResponse.categories

    // 构建级联选择器的选项数据
    buildCategoryCascaderOptions()
  } catch (error: any) {
    console.error('加载分类失败:', error)
    ElMessage.error('加载分类失败')
  }
}

// 构建分类级联选择器的选项数据
const buildCategoryCascaderOptions = () => {
  // 获取自定义分类列表
  const storeCategories = categoryOptions.value
    .filter(opt => opt.type === 'store')
    .map(option => ({
      value: option.id,
      label: option.name
    }))

  // 获取系统分类列表
  const adminCategories = allAdminCategories.value.map(category => ({
    value: `admin-${category.id}`,
    label: category.name
  }))

  categoryCascaderOptions.value = [
    {
      value: 'store',
      label: '自定义分类',
      children: storeCategories.length > 0 ? storeCategories : [{ value: '', label: '暂无分类', disabled: true }]
    },
    {
      value: 'admin',
      label: '系统分类',
      children: adminCategories
    }
  ]
}


const handleFilterChange = () => {
  currentPage.value = 1
  loadProducts()
}

const handleProductSortChange = () => {
  currentPage.value = 1
  loadProducts()
}

const handleSizeChange = (newSize: number) => {
  pageSize.value = newSize
  currentPage.value = 1
  loadProducts()
}

const handleCurrentChange = (newPage: number) => {
  currentPage.value = newPage
  loadProducts()
}

const handleCreateProduct = async () => {
  if (!createFormRef.value) return

  try {
    await createFormRef.value.validate()
  } catch {
    return
  }

  creating.value = true

  try {
    // 保存原始的级联选择器数据，用于确定category_type
    const originalCategoryId = createForm.category_id

    // 处理分类ID：从级联选择器的数组格式中提取实际的分类ID
    let submitForm = { ...createForm }

    if (Array.isArray(submitForm.category_id) && submitForm.category_id.length === 2) {
      // 级联选择器返回的格式：[parentValue, childValue]
      const [parentValue, childValue] = submitForm.category_id

      if (parentValue === 'store') {
        // 店铺分类：直接使用数字ID
        submitForm.category_id = childValue as number
      } else if (parentValue === 'admin' && typeof childValue === 'string' && childValue.startsWith('admin-')) {
        // 系统分类：直接使用系统分类ID，不需要映射
        const adminCategoryId = parseInt(childValue.replace('admin-', ''))

        // 确保该系统分类已被店铺选择（用于前端显示），但商品直接关联系统分类ID
        let isSelected = categoryOptions.value.some(opt =>
          opt.type === 'admin' && opt.adminCategory?.id === adminCategoryId
        )

        if (!isSelected) {
          // 如果该系统分类还没有被选择，自动选择它
          try {
            await categoryApi.selectAdminCategory(adminCategoryId)
            // 重新加载分类选项（确保前端显示正确）
            const unifiedResponse = await categoryApi.getUnifiedCategoryOptions()
            categoryOptions.value = unifiedResponse.options
          } catch (error) {
            console.error('自动选择系统分类失败:', error)
            ElMessage.error('系统分类选择失败，请重试')
            return
          }
        }

        // 直接使用系统分类ID，不使用映射ID
        submitForm.category_id = adminCategoryId
      } else {
        submitForm.category_id = undefined
      }
    } else {
      // 如果格式不正确，设置为空
      submitForm.category_id = undefined
    }

    // 处理category_type：基于原始的级联选择器数据
    const categoryType = Array.isArray(originalCategoryId) && originalCategoryId.length === 2
      ? (originalCategoryId[0] === 'admin' ? 'admin' : 'store')
      : (originalCategoryId ? 'store' : null)

    const finalData = {
      ...submitForm,
      category_type: categoryType
    }

    if (isEditing.value && editingProductId.value) {
      // 编辑商品
      await productApi.updateProduct(editingProductId.value, finalData)
      ElMessage.success('商品更新成功')
    } else {
      // 创建商品
      await productApi.createProduct(finalData)
      ElMessage.success('商品创建成功')
    }

    createDialogVisible.value = false
    loadProducts()
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '操作失败')
  } finally {
    creating.value = false
  }
}

const viewProduct = async (product: Product) => {
  try {
    viewLoading.value = true
    viewDialogVisible.value = true

    const response = await productApi.getProduct(product.id)
    currentViewProduct.value = response
  } catch (error) {
    ElMessage.error('获取商品详情失败')
    viewDialogVisible.value = false
  } finally {
    viewLoading.value = false
  }
}

const editProduct = async (product: Product) => {
  // 先请求详情，成功后再打开编辑对话框，避免先打开再因为 404/错误收回
  try {
    viewLoading.value = true

    // 获取完整的商品详情
    const productDetail = await productApi.getProduct(product.id)

    // 成功后打开编辑对话框并填充表单
    isEditing.value = true
    createDialogVisible.value = true

    // 填充表单
    // 转换分类ID为级联选择器格式
    let categoryIdArray: (number | string)[] = []
    if (productDetail.category_id) {
      if (productDetail.category_type === 'admin') {
        // 系统分类：category_id直接就是bk_product_categories的ID
        // 检查该系统分类是否仍然被店铺选择（用于前端显示）
        const isSelected = categoryOptions.value.some(opt =>
          opt.type === 'admin' && opt.adminCategory?.id === productDetail.category_id
        )

        if (isSelected) {
          // 系统分类：['admin', 'admin-{bkCategoryId}']
          categoryIdArray = ['admin', `admin-${productDetail.category_id}`]
        } else {
          // 如果该系统分类不再被选择，设置为空让用户重新选择
          console.warn('商品引用的系统分类不再被选择，需要重新选择')
          categoryIdArray = []
        }
      } else {
        // 店铺分类：['store', categoryId]
        categoryIdArray = ['store', productDetail.category_id]
      }
    }

    Object.assign(createForm, {
      title: productDetail.title,
      subtitle: productDetail.subtitle || '',
      category_id: categoryIdArray,
      brand: productDetail.brand || '',
      basePrice: productDetail.basePrice,
      description: productDetail.description || ''
    })

    // 加载商品图片
    productImages.value = productDetail.images.map(img => ({
      id: img.id,
      name: `image_${img.id}`,
      url: img.url,
      sortOrder: img.sortOrder,
      status: 'success'
    }))

    // 保存当前编辑的商品ID
    editingProductId.value = product.id
  } catch (error) {
    ElMessage.error('获取商品信息失败')
    // 不打开编辑对话框
    isEditing.value = false
    createDialogVisible.value = false
  } finally {
    viewLoading.value = false
  }
}

const deleteProduct = async (product: Product) => {
  try {
    await ElMessageBox.confirm(
      `确定要下架商品"${product.title}"吗？`,
      '确认下架',
      {
        confirmButtonText: '确定下架',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    await productApi.deleteProduct(product.id)
    ElMessage.success('商品下架成功')
    loadProducts()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.response?.data?.error || '下架失败')
    }
  }
}

const deleteProductPermanent = async (product: Product) => {
  try {
    await ElMessageBox.confirm(
      `确定要删除商品"${product.title}"吗？--删除后不可恢复--`,
      '确认删除',
      {
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    await productApi.deleteProductHard(product.id)
    ElMessage.success('商品删除成功')
    loadProducts()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.response?.data?.error || '删除失败')
    }
  }
}

const toggleProductActive = async (product: Product) => {
  try {
    if (product.isActive === 1) {
      // 下架
      await productApi.deleteProduct(product.id)
      ElMessage.success('商品已下架')
    } else {
      // 上架
      await productApi.publishProduct(product.id)
      ElMessage.success('商品已上架')
    }
    await loadProducts()
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '操作失败')
  }
}

// 图片上传相关方法
const handleImageChange = async (file: any, fileList: any[]) => {
  // 检查文件类型
  const allowedTypes = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']
  if (!allowedTypes.includes(file.raw.type)) {
    ElMessage.error('只支持 JPG、PNG、GIF、WebP 格式的图片')
    return false
  }

  // 检查文件大小（5MB）
  if (file.raw.size > 5 * 1024 * 1024) {
    ElMessage.error('图片大小不能超过5MB')
    return false
  }

  // 如果是新上传的文件，立即上传到服务器
  if (editingProductId.value && file.raw) {
    try {
      imageUploading.value = true
      const response = await productApi.uploadProductImage(editingProductId.value, file.raw, productImages.value.length + 1)
      file.id = response.image.id
      file.url = response.image.url
      file.sortOrder = response.image.sortOrder
      file.status = 'success'
      ElMessage.success('图片上传成功')
    } catch (error) {
      ElMessage.error('图片上传失败')
      // 从文件列表中移除失败的文件
      const index = fileList.findIndex(f => f.uid === file.uid)
      if (index > -1) {
        fileList.splice(index, 1)
      }
    } finally {
      imageUploading.value = false
    }
  }
}

const handleImageRemove = async (file: any) => {
  if (file.id && editingProductId.value) {
    try {
      await productApi.deleteProductImage(editingProductId.value, file.id)
      ElMessage.success('图片删除成功')
    } catch (error) {
      ElMessage.error('图片删除失败')
      // 如果删除失败，重新添加到列表
      productImages.value.push(file)
    }
  }
}

const beforeImageUpload = (file: File) => {
  const allowedTypes = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']
  if (!allowedTypes.includes(file.type)) {
    ElMessage.error('只支持 JPG、PNG、GIF、WebP 格式的图片')
    return false
  }

  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片大小不能超过5MB')
    return false
  }

  // 限制最多上传 5 张图片
  if (productImages.value.length >= 5) {
    ElMessage.error('每个商品最多上传5张图片')
    return false
  }

  return true
}

// 拖拽排序相关方法
const startDrag = (file: any) => {
  // 支持传入 index 或 file 对象
  if (typeof file === 'number') {
    draggedIndex.value = file
  } else {
    draggedIndex.value = productImages.value.findIndex(f => f === file)
  }
}

const handleDragOver = (event: DragEvent, index: number) => {
  event.preventDefault()
  dragOverIndex.value = index
}

const handleDragEnd = async () => {
  // 防止 dragend/drop 导致的重复触发：使用互斥标志保证同一次拖拽只处理一次
  if (dragProcessing.value) return
  dragProcessing.value = true

  if (draggedIndex.value !== -1 && dragOverIndex.value !== -1 && draggedIndex.value !== dragOverIndex.value) {
    const newImages = [...productImages.value]
    const [draggedItem] = newImages.splice(draggedIndex.value, 1)
    newImages.splice(dragOverIndex.value, 0, draggedItem)

    // 更新排序值（从1开始）
    newImages.forEach((img, index) => {
      img.sortOrder = index + 1
    })

    productImages.value = newImages

    // 如果是编辑模式，同步到后端
    if (editingProductId.value) {
      try {
        for (let i = 0; i < newImages.length; i++) {
          if (newImages[i].id) {
            await productApi.updateImageSort(editingProductId.value, newImages[i].id, i + 1)
          }
        }
        ElMessage.success('排序更新成功')
      } catch (error) {
        ElMessage.error('排序更新失败')
      }
    }
  }
  draggedIndex.value = -1
  dragOverIndex.value = -1
  dragProcessing.value = false
}

const handleSortChange = (files: any[]) => {
  productImages.value = files
}

const triggerFileSelect = () => {
  if (fileInputRef.value) fileInputRef.value.click()
}

const onFilesSelected = async (event: Event) => {
  const input = event.target as HTMLInputElement
  if (!input || !input.files) return
  const files = Array.from(input.files)
  await uploadImageFiles(files)
  input.value = ''
}

// simple preview opener removed (replaced by enhanced viewer openImagePreview)

const uploadImageFiles = async (files: File[]) => {
  for (const file of files) {
    // 文件校验（复用之前的规则）
    const allowedTypes = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']
    if (!allowedTypes.includes(file.type)) {
      ElMessage.error('只支持 JPG、PNG、GIF、WebP 格式的图片')
      continue
    }
    if (file.size > 5 * 1024 * 1024) {
      ElMessage.error('图片大小不能超过5MB')
      continue
    }

    // 如果处于编辑模式并有后端商品 id，上传到后端
    if (editingProductId.value) {
      try {
        imageUploading.value = true
        const response = await productApi.uploadProductImage(editingProductId.value, file, productImages.value.length + 1)
        productImages.value.push({
          id: response.image.id,
          name: `image_${response.image.id}`,
          url: response.image.url,
          sortOrder: response.image.sortOrder,
          status: 'success'
        })
        // 立即更新列表中该商品的图片（避免必须刷新列表才能看到）
        const prodIndex = products.value.findIndex(p => p.id === editingProductId.value)
        if (prodIndex > -1) {
          const prod = products.value[prodIndex]
          prod.images = prod.images ? [...prod.images] : []
          const existingIdx = prod.images.findIndex(img => img.sortOrder === response.image.sortOrder)
          if (existingIdx > -1) {
            prod.images[existingIdx].url = response.image.url
          } else {
            prod.images.push({ url: response.image.url, sortOrder: response.image.sortOrder })
            prod.images.sort((a: any, b: any) => (a.sortOrder || 0) - (b.sortOrder || 0))
          }
          // replace to trigger reactivity
          products.value.splice(prodIndex, 1, JSON.parse(JSON.stringify(prod)))
        }
        ElMessage.success('图片上传成功')
      } catch (error) {
        ElMessage.error('图片上传失败')
      } finally {
        imageUploading.value = false
      }
    } else {
      // 未保存商品时，使用本地预览（不会上传）
      const previewUrl = URL.createObjectURL(file)
      productImages.value.push({
        id: undefined,
        name: file.name,
        url: previewUrl,
        sortOrder: productImages.value.length + 1,
        status: 'success'
      })
    }
  }
}


// 将用户输入的 attrs 文本直接存为字符串（后端现在不需要 JSON 列）
const parseAttrsToJsonString = (input?: string): string | undefined => {
  if (!input || typeof input !== 'string') return undefined
  return input.trim()
}

// 把后端存储的 attrs JSON 字符串或普通字符串，转换为编辑输入的可读格式 "键:值,键:值"
const convertAttrsToEditableString = (attrs?: string): string => {
  if (!attrs) return ''
  try {
    // 如果是已经存储的 JSON（对象或数组），尝试解析
    const parsed = JSON.parse(attrs)
    if (typeof parsed === 'object' && !Array.isArray(parsed)) {
      return Object.entries(parsed).map(([k, v]) => `${k}:${v}`).join(',')
    }
    if (Array.isArray(parsed)) {
      // 如果是数组，尝试连接元素
      return parsed.map(item => (typeof item === 'string' ? item : JSON.stringify(item))).join(',')
    }
    // 其他类型（如 string/number），直接返回其字符串形式
    return String(parsed)
  } catch (e) {
    // 不是 JSON，直接返回原始字符串
    return attrs
  }
}


// 确认并删除图片（包含后端 OSS 删除）
const confirmDeleteImage = async (file: any) => {
  try {
    await ElMessageBox.confirm('确定要删除这张图片吗？', '确认删除', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })

    // 如果是已保存到后端的图片，调用后端删除接口
    if (file.id && editingProductId.value) {
      try {
        await productApi.deleteProductImage(editingProductId.value, file.id)
        // 从列表中移除
        const idx = productImages.value.findIndex(f => f === file || f.id === file.id)
        if (idx > -1) productImages.value.splice(idx, 1)
        ElMessage.success('图片删除成功')
      } catch (error: any) {
        ElMessage.error(error.response?.data?.error || '图片删除失败')
      }
    } else {
      // 否则直接从本地列表中移除（未上传的临时文件）
      const idx = productImages.value.findIndex(f => f === file)
      if (idx > -1) productImages.value.splice(idx, 1)
      // 不再使用 el-upload 的 handleRemove，直接更新列表即可
    }
  } catch (e) {
    // 用户取消或出错，忽略
  }
}

// SKU 管理相关方法
const manageSkus = async (product: Product) => {
  currentProduct.value = product
  skuDialogVisible.value = true
  await loadProductSkus()
}

const loadProductSkus = async () => {
  if (!currentProduct.value) return

  skuLoading.value = true
  try {
    const response = await productApi.getProductSkus(currentProduct.value.id)
    productSkus.value = response.skus
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '加载SKU失败')
  } finally {
    skuLoading.value = false
  }
}

const addSku = () => {
  editingSku.value = null
  skuForm.attrs = ''
  skuForm.price = 0
  skuForm.marketPrice = undefined
  skuFormVisible.value = true
}

const editSku = (sku: ProductSku) => {
  editingSku.value = sku
  skuForm.attrs = convertAttrsToEditableString(sku.attrs)
  skuForm.price = sku.price
  skuForm.marketPrice = sku.marketPrice
  skuFormVisible.value = true
}

const deleteSku = async (sku: ProductSku) => {
  if (!currentProduct.value) return

  try {
    await ElMessageBox.confirm(
      `确定要删除这个SKU吗？`,
      '确认删除',
      {
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    await productApi.deleteProductSku(currentProduct.value.id, sku.id)
    ElMessage.success('SKU删除成功')
    await loadProductSkus()
  } catch (error: any) {
    if (error !== 'cancel') {
      ElMessage.error(error.response?.data?.error || '删除SKU失败')
    }
  }
}

const saveSku = async () => {
  if (!currentProduct.value) return

  try {
    await skuFormRef.value.validate()

    if (editingSku.value) {
      // 更新SKU
      await productApi.updateProductSku(currentProduct.value.id, editingSku.value.id, {
        attrs: parseAttrsToJsonString(skuForm.attrs) || undefined,
        price: skuForm.price,
        marketPrice: skuForm.marketPrice ?? 0
      })
      ElMessage.success('SKU更新成功')
    } else {
      // 添加SKU
      await productApi.addProductSku(currentProduct.value.id, {
        attrs: parseAttrsToJsonString(skuForm.attrs) || undefined,
        price: skuForm.price,
        marketPrice: skuForm.marketPrice ?? 0
      })
      ElMessage.success('SKU添加成功')
    }

    skuFormVisible.value = false
    await loadProductSkus()
    // 刷新商品列表以更新SKU数量
    await loadProducts()
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '保存SKU失败')
  }
}

onMounted(async () => {
  // 延迟加载分类数据（用于筛选）
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
  loadCategories()
    }, { timeout: 500 })
  } else {
    setTimeout(() => {
      loadCategories()
    }, 100)
  }

  // 延迟加载商品数据
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
  loadProducts()
    }, { timeout: 800 })
  } else {
    setTimeout(() => {
      loadProducts()
    }, 200)
  }
})
</script>

<style scoped>
.products {
  max-width: 1200px;
  margin: 0 auto;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.header-content {
  display: flex;
  align-items: center;
  gap: 12px;
}

.product-count {
  display: flex;
  align-items: center;
  gap: 8px;
}

.count-text {
  font-size: 14px;
  color: #909399;
}

.filters {
  margin-bottom: 20px;
  padding: 20px;
  background: #f8f9fa;
  border-radius: 8px;
}

.sort-filters {
  margin-top: 15px;
}

/* 确保表格滚动条正常显示 */
.el-table {
  overflow: hidden;
}

.el-table__body-wrapper {
  overflow-y: auto !important;
}

/* 筛选区下拉最小宽度，防止文本被截断 */
.filters .filter-select {
  min-width: 200px;
}
.filters .filter-select .el-select__caret {
  right: 8px;
}

@media (max-width: 640px) {
  .filters .filter-select {
    min-width: 120px;
  }
}

.product-info {
  display: flex;
  align-items: center;
  gap: 12px;
}

.product-image {
  width: 60px;
  height: 60px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid #e4e7ed;
  cursor: pointer;
}
.product-image.placeholder {
  background: #f5f7f9;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #909399;
}

.product-details {
  flex: 1;
}

.product-title {
  font-weight: 500;
  color: #303133;
  margin-bottom: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-subtitle {
  font-size: 12px;
  color: #909399;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.price {
  font-weight: 600;
  color: #f56c6c;
  font-size: 16px;
}

.pagination {
  margin-top: 20px;
  display: flex;
  justify-content: center;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.sku-management {
  max-height: 400px;
  overflow-y: auto;
}

/* 确保 SKU 列表的操作单元格内按钮不换行，保持一行显示 */
.sku-action-cell .cell {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: flex-start;
  flex-wrap: nowrap;
}
.sku-action-cell .el-button {
  white-space: nowrap;
}
.sku-action-cell {
  min-width: 160px;
}
.sku-action-cell .el-button {
  padding: 4px 8px;
  font-size: 12px;
}

.sku-header {
  margin-bottom: 20px;
  display: flex;
  justify-content: flex-end;
}

.market-price {
  text-decoration: line-through;
  color: #909399;
}

.action-buttons {
  display: flex;
  gap: 8px;
  flex-wrap: nowrap;
  align-items: center;
  overflow: hidden;
}

.action-buttons .el-button {
  white-space: nowrap;
  padding: 4px 8px;
  font-size: 13px;
}

/* 下架商品行的特殊样式 */
.product-disabled-row {
  opacity: 0.6;
}
.product-disabled-row .product-title,
.product-disabled-row .product-subtitle {
  color: #9aa0a6;
}

/* 整行灰色样式（下架状态） */
.el-table .product-disabled-row {
  background: #f5f7f9 !important;
}
/* 保持操作按钮可点击且样式正常（不受行文本灰色影响） */
.product-disabled-row .el-button {
  opacity: 1 !important;
  pointer-events: auto !important;
  filter: none !important;
}

/* 在窄屏下允许换行以避免出现水平滚动条 */
@media (max-width: 960px) {
  .action-buttons {
    flex-wrap: wrap;
    overflow: visible;
  }
  .action-buttons .el-button {
    margin-bottom: 6px;
  }
  /* 进一步让操作列在窄屏下自适应宽度 */
  .el-table .el-table__body-wrapper td .action-buttons {
    justify-content: flex-start;
  }
}

.product-detail {
  max-height: 70vh;
  overflow-y: auto;
}

.product-images-section,
.product-skus-section {
  margin-top: 20px;
}

.product-images-section h4,
.product-skus-section h4 {
  margin-bottom: 15px;
  color: #303133;
  font-weight: 500;
}

.product-images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.product-detail-image {
  width: 140px;
  height: 140px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid #e4e7ed;
  cursor: pointer;
}

.product-skus-section .el-table {
  margin-top: 10px;
}

/* SKU attrs 2-line ellipsis */
.two-line-ellipsis {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: normal;
  word-break: break-word;
}

.char-count {
  text-align: right;
  font-size: 12px;
  color: #909399;
  margin-top: 6px;
}

.product-images-upload {
  margin-top: 20px;
}

.upload-section {
  width: 100%;
}

.product-image-uploader .el-upload--picture-card {
  width: calc((100% - 16px) / 3);
  aspect-ratio: 1 / 1;
  padding: 0;
  box-sizing: border-box;
  max-width: 120px;
  min-width: 80px;
  position: relative;
  overflow: hidden;
}

.product-image-uploader :deep(.el-upload--picture-card .el-upload__inner) {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  padding: 0;
  box-sizing: border-box;
}

.product-image-uploader :deep(.el-upload-list__item) {
  position: relative;
  overflow: hidden;
}

.product-image-uploader :deep(.el-upload-list__item .el-upload-list__item__img),
.product-image-uploader :deep(.el-upload-list__item .el-upload-list__item__img img) {
  position: absolute;
  inset: 0;
  width: 100% !important;
  height: 100% !important;
  object-fit: cover !important;
  display: block;
}

.image-item {
  position: relative;
  width: calc((100% - 16px) / 3);
  aspect-ratio: 1 / 1;
  cursor: grab;
  border-radius: 6px;
  overflow: hidden;
  border: 0;
  transition: all 0.12s;
  max-width: 120px;
  min-width: 80px;
  box-sizing: border-box;
}

.image-item:hover {
  border-color: #409eff;
  transform: translateY(-1px);
  box-shadow: 0 6px 14px rgba(64, 158, 255, 0.12);
}

.image-item.dragging {
  opacity: 0.5;
  transform: rotate(5deg);
}

.image-item.drag-over {
  outline: 2px dashed #409eff;
  transform: translateY(-4px);
  box-shadow: 0 8px 18px rgba(64, 158, 255, 0.12);
}

.upload-image-preview {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 6px;
  box-sizing: border-box;
  cursor: pointer;
}

.image-preview-img {
  max-width: 90vw;
  max-height: 80vh;
  object-fit: contain;
  border-radius: 6px;
}

.image-actions {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  background: linear-gradient(to top, rgba(0, 0, 0, 0.75), transparent);
  padding: 6px 4px 4px 4px;
  border-radius: 0 0 6px 6px;
  display: flex;
  justify-content: center;
  align-items: center;
  opacity: 0;
  transition: opacity 0.12s;
}

.image-item:hover .image-actions {
  opacity: 1;
}

.drag-handle {
  color: white;
  font-size: 14px;
  cursor: grab;
}

.drag-handle:active {
  cursor: grabbing;
}

.upload-tips {
  margin-top: 10px;
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
}

.upload-tips p {
  margin: 0;
}

/* 右上角删除按钮样式 */
.image-delete-top {
  position: absolute;
  top: 6px;
  right: 6px;
  z-index: 10;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 4px;
}

/* 覆盖 Element Plus 上传列表默认样式，使列表紧贴图片并去除额外间距 */
.product-image-uploader :deep(.el-upload-list) {
  padding: 0;
  margin: 0;
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: flex-start;
}

.product-image-uploader :deep(.el-upload-list__item) {
  width: calc((100% - 16px) / 3) !important;
  aspect-ratio: 1 / 1 !important;
  margin: 0 !important;
  padding: 0 !important;
  box-sizing: border-box;
  border: none !important;
  max-width: 120px !important;
  min-width: 80px !important;
}

/* 当使用 file-only 手工渲染时，使用响应式三列布局 */
.product-image-uploader.file-only {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.product-image-uploader.file-only .image-item {
  width: calc((100% - 16px) / 3);
  aspect-ratio: 1 / 1;
  box-sizing: border-box;
  position: relative;
}
.product-image-uploader.file-only .image-item .upload-image-preview {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover !important;
}
.product-image-uploader.file-only .upload-tips {
  width: 100%;
  margin-top: 8px;
}

.product-image-uploader :deep(.el-upload-list__item .el-upload-list__item__content),
.product-image-uploader :deep(.el-upload-list__item .el-upload-list__item__file) {
  width: 100% !important;
  height: 100% !important;
  padding: 0 !important;
  margin: 0 !important;
}

.product-image-uploader :deep(.el-upload-list__item .el-upload-list__item__img) {
  width: 100% !important;
  height: 100% !important;
  object-fit: cover !important;
}

/* 自定义 uploader 列表与上传卡片 */
.product-image-uploader.custom-uploader .custom-upload-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.product-image-uploader.custom-uploader .upload-card {
  display: flex;
  align-items: center;
  justify-content: center;
  width: calc((100% - 16px) / 3);
  aspect-ratio: 1 / 1;
  max-width: 120px;
  min-width: 80px;
  border-radius: 6px;
  border: 1px dashed #d9eaff;
  background: #fbfdff;
  cursor: pointer;
  box-sizing: border-box;
}
.product-image-uploader.custom-uploader .upload-card .upload-inner {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: #909399;
}

/* 禁用时显示为不可点击的样式（按钮可见但不可点击） */
.product-image-uploader.uploader-disabled .el-upload__inner {
  opacity: 0.6;
  cursor: not-allowed;
  pointer-events: none;
}

.disabled-text {
  color: #909399;
  font-size: 13px;
}

/* 当禁用时，保留可视按钮但避免出现空白方框（让图标/文案居中并美化边框） */
.product-image-uploader.uploader-disabled .el-upload--picture-card {
  border: 1px dashed #cfe4ff;
  background: #fbfdff;
}
.product-image-uploader.uploader-disabled .el-upload__inner {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100%;
  padding: 0;
}
.product-image-uploader.uploader-disabled .el-upload__inner .el-icon {
  color: #c0c4cc;
  font-size: 22px;
}
.product-image-uploader.uploader-disabled .disabled-text {
  margin-top: 6px;
  color: #909399;
}
/* 当达到上限时，隐藏上传触发的最后一个列表项（避免出现空白轮廓） */
.product-image-uploader.uploader-disabled .el-upload-list__item:last-child {
  display: none !important;
}

/* 分类选择样式 */
.category-option {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.admin-category {
  background: linear-gradient(135deg, #f0f9ff 0%, #e0f2fe 100%);
  padding: 4px 8px;
  border-radius: 4px;
  border: 1px solid #bae6fd;
}

.admin-category-name {
  font-weight: 500;
  color: #0369a1;
}

.system-tag {
  background: #dbeafe;
  color: #1e40af;
  border: 1px solid #bfdbfe;
  font-size: 10px;
  padding: 2px 4px;
  margin: 0 4px;
}

.admin-category-desc {
  font-size: 12px;
  color: #64748b;
  margin-left: auto;
  opacity: 0.8;
}

.filter-category-option {
  display: flex;
  align-items: center;
  gap: 6px;
}

.system-tag-mini {
  background: #dbeafe;
  color: #1e40af;
  border: 1px solid #bfdbfe;
  font-size: 9px;
  padding: 1px 3px;
}


/* 图片查看器样式覆盖，确保位于最上层并且接收事件 */
.image-viewer-dialog {
  z-index: 9999 !important;
}
.image-viewer {
  background: rgba(0, 0, 0, 0.88);
  height: 100vh;
  display: flex;
  flex-direction: column;
  color: #ffffff;
}
.viewer-topbar {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 16px;
  background: transparent;
}
.viewer-title {
  font-size: 16px;
  font-weight: 600;
}
.viewer-controls {
  display: flex;
  gap: 8px;
}
.viewer-stage {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  overflow: hidden;
  touch-action: none;
  pointer-events: auto;
}
.viewer-image {
  max-width: 90%;
  max-height: calc(100vh - 80px);
  user-select: none;
  -webkit-user-drag: none;
  transform-origin: center center;
  will-change: transform;
}

/* 自定义覆盖层样式，优先级极高，替代 el-dialog */
.image-overlay {
  position: fixed;
  inset: 0;
  z-index: 2147483647;
  display: flex;
  flex-direction: column;
  background: rgba(0,0,0,0.88);
  color: #fff;
  align-items: stretch;
}
.overlay-topbar {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 16px;
  background: transparent;
}
.overlay-stage {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  touch-action: none;
  pointer-events: auto;
}

/* 现代化按钮样式：半透明玻璃、圆角、悬浮动画 */
.overlay-topbar {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 20px;
  gap: 12px;
  background: linear-gradient(180deg, rgba(255,255,255,0.02), rgba(255,255,255,0.01));
  backdrop-filter: blur(6px);
  box-shadow: 0 6px 20px rgba(0,0,0,0.45);
}
.viewer-title {
  font-size: 18px;
  font-weight: 600;
  color: rgba(255,255,255,0.95);
  letter-spacing: 0.2px;
}
.viewer-controls {
  display: flex;
  gap: 10px;
  align-items: center;
}
.viewer-controls .el-button {
  background: rgba(255,255,255,0.06);
  color: #fff;
  border-radius: 10px;
  padding: 6px 10px;
  min-width: 38px;
  height: 38px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(255,255,255,0.06);
  box-shadow: 0 6px 18px rgba(0,0,0,0.35);
  transition: transform 0.12s ease, background 0.12s ease, box-shadow 0.12s ease;
}
.viewer-controls .el-button:hover {
  transform: translateY(-3px);
  background: rgba(255,255,255,0.09);
  box-shadow: 0 10px 26px rgba(0,0,0,0.45);
}
.viewer-controls .el-button[disabled] {
  opacity: 0.5;
  transform: none;
}
.viewer-controls .el-button--danger {
  background: linear-gradient(90deg, rgba(255,70,70,0.12), rgba(255,30,30,0.12));
  border: 1px solid rgba(255,70,70,0.12);
}
.viewer-controls .el-button--danger:hover {
  background: linear-gradient(90deg, rgba(255,70,70,0.18), rgba(255,30,30,0.18));
}

/* 小屏时让按钮更紧凑 */
@media (max-width: 640px) {
  .viewer-title { font-size: 16px; }
  .viewer-controls .el-button { padding: 6px; height: 34px; min-width: 34px; border-radius: 8px; }
}
/* 深度覆盖 Element Plus 弹窗相关层，确保查看器在最上层并且遮罩不拦截点击 */
:deep(.image-viewer-dialog) {
  z-index: 99999 !important;
}
:deep(.image-viewer-dialog) .el-overlay {
  z-index: 99998 !important;
}
:deep(.image-viewer-dialog) .el-dialog__wrapper {
  z-index: 99999 !important;
  pointer-events: auto;
}
</style>