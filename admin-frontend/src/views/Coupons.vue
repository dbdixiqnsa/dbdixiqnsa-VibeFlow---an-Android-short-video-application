<template>
  <div class="coupons-page">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1 class="page-title">优惠券管理</h1>
      <p class="page-description">创建和管理商城的优惠券活动</p>
    </div>

    <!-- 筛选栏 -->
    <div class="filter-bar">
      <div class="filter-group">
        <!-- 优惠券类型筛选 -->
        <div class="filter-item">
          <label class="filter-label">类型:</label>
          <select
            v-model="filters.type"
            class="filter-select"
            @change="handleSearch"
          >
            <option :value="undefined">全部类型</option>
            <option value="FULL_REDUCE">满减券</option>
            <option value="DISCOUNT">折扣券</option>
          </select>
        </div>

        <!-- 状态筛选 -->
        <div class="filter-item">
          <label class="filter-label">状态:</label>
          <select
            v-model="filters.status"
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
          <label class="filter-label">关键词:</label>
          <input
            v-model="filters.keyword"
            type="text"
            class="filter-input"
            placeholder="搜索优惠券名称"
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
          <button
            type="button"
            class="btn btn-create"
            @click="openCreateDialog"
          >
            创建优惠券
          </button>
        </div>
      </div>
    </div>

    <!-- 优惠券列表 -->
    <div class="content-main">
      <div class="content-wrapper">
        <!-- 加载状态 -->
        <div v-if="loading" class="loading-state">
          <div class="spinner"></div>
          <p>加载中...</p>
        </div>

        <!-- 无数据状态 -->
        <div v-else-if="coupons.length === 0" class="empty-state">
          <div class="empty-icon">🎫</div>
          <h3 class="empty-title">暂无优惠券</h3>
          <p class="empty-description">当前没有优惠券数据</p>
        </div>

        <!-- 数据表格 -->
        <div v-else class="coupons-table-wrapper">
          <div class="table-scroll-container" :style="{ maxHeight: tableMaxHeight + 'px' }">
            <table class="coupons-table">
              <thead>
                <tr>
                  <th style="width: 200px;">优惠券名称</th>
                  <th style="width: 80px;">类型</th>
                  <th style="width: 120px;">优惠内容</th>
                  <th style="width: 100px;">使用门槛</th>
                  <th style="width: 100px;">发放/剩余</th>
                  <th style="width: 180px;">有效期</th>
                  <th style="width: 60px;">状态</th>
                  <th style="width: 160px;">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="coupon in coupons" :key="coupon.id">
                  <td>
                    <div class="coupon-name-cell">
                      <span class="coupon-name" :title="coupon.name">
                        {{ coupon.name }}
                      </span>
                      <span v-if="coupon.isNewUserOnly === 1" class="new-user-tag">新用户</span>
                    </div>
                  </td>
                  <td>
                    <span
                      class="type-badge"
                      :class="coupon.type === 'FULL_REDUCE' ? 'type-full-reduce' : 'type-discount'"
                    >
                      {{ coupon.type === 'FULL_REDUCE' ? '满减券' : '折扣券' }}
                    </span>
                  </td>
                  <td>
                    <span class="discount-value text-ellipsis" :title="coupon.discountDesc">
                      {{ coupon.discountDesc || '-' }}
                    </span>
                  </td>
                  <td>
                    <span class="text-ellipsis" :title="coupon.thresholdAmount > 0 ? '满' + formatPrice(coupon.thresholdAmount) + '元' : '无门槛'">
                      {{ coupon.thresholdAmount > 0 ? '满' + formatPrice(coupon.thresholdAmount) + '元' : '无门槛' }}
                    </span>
                  </td>
                  <td>
                    <span class="text-ellipsis">
                      <template v-if="coupon.totalCount !== null">
                        {{ coupon.claimedCount || 0 }} / {{ coupon.totalCount }}
                      </template>
                      <template v-else>{{ coupon.claimedCount || 0 }} / 不限</template>
                    </span>
                  </td>
                  <td>
                    <span class="date-value text-ellipsis" :class="{ 'text-permanent': coupon.isPermanent === 1 }" :title="coupon.isPermanent === 1 ? '永久有效' : formatDate(coupon.startTime) + ' ~ ' + formatDate(coupon.endTime)">
                      <template v-if="coupon.isPermanent === 1">永久有效</template>
                      <template v-else>{{ formatDate(coupon.startTime) }} ~ {{ formatDate(coupon.endTime) }}</template>
                    </span>
                  </td>
                  <td>
                    <span
                      class="status-badge"
                      :class="coupon.status === 1 ? 'status-active' : 'status-inactive'"
                    >
                      {{ coupon.status === 1 ? '上架' : '下架' }}
                    </span>
                  </td>
                  <td>
                    <div class="action-buttons">
                      <button
                        class="btn btn-sm btn-outline"
                        @click="viewCouponDetail(coupon)"
                      >
                        详情
                      </button>
                      <button
                        class="btn btn-sm btn-outline"
                        @click="openEditDialog(coupon)"
                      >
                        编辑
                      </button>
                      <button
                        v-if="coupon.status === 1"
                        class="btn btn-sm btn-warning-outline"
                        @click="handleToggleStatus(coupon)"
                      >
                        下架
                      </button>
                      <button
                        v-else
                        class="btn btn-sm btn-success-outline"
                        @click="handleToggleStatus(coupon)"
                      >
                        上架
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

    <!-- 创建/编辑优惠券弹窗 -->
    <Modal
      v-model:visible="dialogVisible"
      :title="dialogMode === 'create' ? '创建优惠券' : '编辑优惠券'"
      :width="600"
      height="80vh"
      @cancel="closeDialog"
      @ok="handleSubmit"
    >
      <div class="form-container">
        <div class="form-group">
          <label class="form-label required">优惠券名称</label>
          <input
            v-model="formData.name"
            type="text"
            class="form-input"
            placeholder=""
            maxlength="100"
          />
        </div>

        <div class="form-row">
          <div class="form-group">
            <label class="form-label required">优惠券类型</label>
            <select v-model="formData.type" class="form-select" :disabled="dialogMode === 'edit'">
              <option value="FULL_REDUCE">满减券</option>
              <option value="DISCOUNT">折扣券</option>
            </select>
          </div>
        </div>

        <!-- 折扣滑块 - 仅折扣券显示 -->
        <div v-if="formData.type === 'DISCOUNT'" class="slider-section">
          <label class="form-label required">选择折扣</label>
          <div class="slider-container">
            <div class="slider-header">
              <span class="slider-value">{{ getDiscountLabel(formData.discountValue) }}</span>
              <span class="slider-desc">立省 {{ Math.round((1 - formData.discountValue) * 100) }}%</span>
            </div>
            <el-slider
              v-model="formData.discountValue"
              :min="0"
              :max="0.9"
              :step="0.05"
              :show-tooltip="false"
              class="discount-el-slider"
            />
            <div class="slider-labels">
              <span>免费</span>
              <span>9折</span>
            </div>
          </div>
        </div>

        <!-- 满减券金额 - 仅满减券显示 -->
        <div v-if="formData.type === 'FULL_REDUCE'" class="form-row">
          <div class="form-group">
            <label class="form-label required">优惠金额</label>
            <input
              v-model.number="formData.discountValue"
              type="number"
              class="form-input"
              placeholder="例如：10"
              min="0"
              step="0.01"
            />
          </div>
        </div>

        <div class="form-row">
          <div class="form-group">
            <label class="form-label">使用门槛（满X元）</label>
            <input
              v-model.number="formData.thresholdAmount"
              type="number"
              class="form-input"
              placeholder="0表示无门槛"
              min="0"
              step="0.01"
            />
          </div>
          <div v-if="formData.type === 'DISCOUNT'" class="form-group">
            <label class="form-label">最高减免金额</label>
            <input
              v-model.number="formData.maxDiscountAmount"
              type="number"
              class="form-input"
              placeholder="例如：50"
              min="0"
              step="0.01"
            />
          </div>
        </div>

        <div class="form-row">
          <div class="form-group">
            <label class="form-label">发放数量</label>
            <input
              v-model.number="formData.totalCount"
              type="number"
              class="form-input"
              placeholder="留空表示不限量"
              min="1"
            />
          </div>
          <div class="form-group">
            <label class="form-label" :class="{ required: formData.isPermanent !== 1 }">有效期</label>
            <div class="date-range-input">
              <input
                v-model="formData.startTime"
                type="date"
                class="form-input"
                :disabled="formData.isPermanent === 1"
              />
              <span class="date-separator">至</span>
              <input
                v-model="formData.endTime"
                type="date"
                class="form-input"
                :disabled="formData.isPermanent === 1"
              />
            </div>
          </div>
        </div>

        <div class="form-row">
          <div class="form-group">
            <label class="form-label">
              <input
                v-model="formData.isPermanent"
                type="checkbox"
                :true-value="1"
                :false-value="0"
                class="form-checkbox"
              />
              永久有效
            </label>
            <p class="form-hint">勾选后，优惠券将在领取后永久有效</p>
          </div>
        </div>

        <!-- 监听永久有效状态，清除日期 -->
        <div v-if="formData.isPermanent === 1" style="display:none">
          {{ formData.startTime = '', formData.endTime = '' }}
        </div>

        <div class="form-group">
          <label class="form-label">优惠券说明</label>
          <textarea
            v-model="formData.description"
            class="form-textarea"
            placeholder="描述优惠券的使用说明..."
            rows="3"
            maxlength="500"
          ></textarea>
        </div>

        <div class="form-group">
          <label class="form-label required">状态</label>
          <select v-model="formData.status" class="form-select">
            <option :value="1">立即上架</option>
            <option :value="0">暂不上架</option>
          </select>
        </div>
      </div>
    </Modal>

    <!-- 优惠券详情弹窗 -->
    <Modal
      v-model:visible="detailDialogVisible"
      title="优惠券详情"
      :width="700"
      height="80vh"
      :show-footer="false"
      @cancel="closeDetailDialog"
    >
      <div class="detail-tabs">
        <button
          class="detail-tab"
          :class="{ active: detailTab === 'info' }"
          @click="detailTab = 'info'"
        >
          基本信息
        </button>
        <button
          class="detail-tab"
          :class="{ active: detailTab === 'claims' }"
          @click="switchToClaimsTab"
        >
          领取记录
        </button>
      </div>

      <!-- 基本信息 Tab -->
      <div v-if="detailTab === 'info'" class="detail-content">
        <div class="detail-grid">
          <div class="detail-item">
            <span class="detail-label">优惠券名称</span>
            <span class="detail-value">{{ currentCoupon?.name }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">类型</span>
            <span class="detail-value">{{ currentCoupon?.typeDesc }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">优惠内容</span>
            <span class="detail-value discount-text">{{ currentCoupon?.discountDesc }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">使用门槛</span>
            <span class="detail-value">{{ currentCoupon?.thresholdAmount > 0 ? '满' + formatPrice(currentCoupon?.thresholdAmount) + '元' : '无门槛' }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">发放数量</span>
            <span class="detail-value">{{ currentCoupon?.totalCount !== null ? currentCoupon?.totalCount : '不限量' }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">已领取</span>
            <span class="detail-value">{{ currentCoupon?.claimedCount || 0 }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">已使用</span>
            <span class="detail-value">{{ currentCoupon?.usedCount || 0 }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">未使用</span>
            <span class="detail-value">{{ currentCoupon?.unusedCount || 0 }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">已过期</span>
            <span class="detail-value">{{ currentCoupon?.expiredCount || 0 }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">有效期</span>
            <span class="detail-value" :class="{ 'text-permanent': currentCoupon?.isPermanent === 1 }">
              <template v-if="currentCoupon?.isPermanent === 1">永久有效</template>
              <template v-else>{{ formatDate(currentCoupon?.startTime) }} 至 {{ formatDate(currentCoupon?.endTime) }}</template>
            </span>
          </div>
          <div class="detail-item">
            <span class="detail-label">状态</span>
            <span class="detail-value">
              <span
                class="status-badge"
                :class="currentCoupon?.status === 1 ? 'status-active' : 'status-inactive'"
              >
                {{ currentCoupon?.statusDesc }}
              </span>
            </span>
          </div>
          <div class="detail-item">
            <span class="detail-label">新用户专享</span>
            <span class="detail-value">{{ currentCoupon?.isNewUserOnly === 1 ? '是' : '否' }}</span>
          </div>
          <div class="detail-item full-width">
            <span class="detail-label">描述</span>
            <span class="detail-value">{{ currentCoupon?.description || '无' }}</span>
          </div>
        </div>
      </div>

      <!-- 领取记录 Tab -->
      <div v-if="detailTab === 'claims'" class="claims-content">
        <div class="claims-summary">
          共 {{ claimsTotal }} 条记录
        </div>
        <div class="claims-table-wrapper">
          <table class="claims-table">
            <thead>
              <tr>
                <th>用户ID</th>
                <th>领取时间</th>
                <th>状态</th>
                <th>使用时间</th>
                <th>关联订单</th>
                <th>过期时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="claimsLoading">
                <td colspan="6" class="loading-cell">
                  <div class="loading-spinner"></div>
                  加载中...
                </td>
              </tr>
              <tr v-else-if="claims.length === 0">
                <td colspan="6" class="empty-cell">暂无领取记录</td>
              </tr>
              <tr v-for="claim in claims" :key="claim.id">
                <td>{{ claim.userId }}</td>
                <td>{{ formatDateTime(claim.receivedAt) }}</td>
                <td>
                  <span class="status-badge" :class="getClaimStatusClass(claim.status)">
                    {{ claim.statusDesc }}
                  </span>
                </td>
                <td>{{ claim.usedAt ? formatDateTime(claim.usedAt) : '-' }}</td>
                <td>{{ claim.usedOrderId || '-' }}</td>
                <td>
                  <span :class="{ 'text-permanent': claim.isPermanent === 1 }">
                    <template v-if="claim.isPermanent === 1">永久有效</template>
                    <template v-else>{{ formatDateTime(claim.expireAt) }}</template>
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="claims-pagination">
          <button
            class="btn btn-sm btn-outline"
            :disabled="claimsPage === 0"
            @click="loadClaims(claimsPage - 1)"
          >上一页</button>
          <span class="pagination-info">{{ claimsPage + 1 }} / {{ claimsTotalPages }}</span>
          <button
            class="btn btn-sm btn-outline"
            :disabled="claimsPage >= claimsTotalPages - 1"
            @click="loadClaims(claimsPage + 1)"
          >下一页</button>
        </div>
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getCoupons, createCoupon, updateCoupon, updateCouponStatus, getCouponDetail, getCouponClaims, type Coupon, type CreateCouponRequest } from '@/api/coupon'
import PaginationControls from '../components/PaginationControls.vue'
import Modal from '../components/Modal.vue'

// 分页和加载状态
const loading = ref(false)
const coupons = ref<Coupon[]>([])
const tableMaxHeight = ref(600)

// 分页状态
const pagination = reactive({
  current: 1,
  size: 10,
  total: 0
})

// 详情弹窗 Tab 状态
const detailTab = ref<'info' | 'claims'>('info')
// 领取记录状态
const claimsLoading = ref(false)
const claims = ref<any[]>([])
const claimsTotal = ref(0)
const claimsPage = ref(0)
const claimsTotalPages = ref(1)

// 筛选条件
const filters = reactive<{
  keyword?: string
  type?: string
  status?: number
}>({})

// 折扣滑块映射（0 = 免费，0.9 = 9折）
const discountValueToLabel = (value: number): string => {
  if (value === 0) return '免费'
  if (value === 1) return '无折扣'
  return `${(value * 10).toFixed(1)}折`
}

const getDiscountLabel = (value: number): string => {
  if (value === 0) return '免费'
  if (value === 1) return '无折扣'
  return `${(value * 10).toFixed(1)}折`
}

// 弹窗相关
const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const detailDialogVisible = ref(false)
const currentCoupon = ref<Coupon | null>(null)

// 表单数据
const formData = ref<CreateCouponRequest>({
  name: '',
  type: 'FULL_REDUCE',
  thresholdAmount: 0,
  discountValue: 0,
  maxDiscountAmount: undefined,
  totalCount: undefined,
  startTime: '',
  endTime: '',
  description: '',
  status: 1,
  isNewUserOnly: 0,
  isPermanent: 0
})

// 加载优惠券列表
const loadCoupons = async () => {
  loading.value = true
  try {
    const response = await getCoupons({
      page: pagination.current - 1,
      size: pagination.size,
      keyword: filters.keyword,
      type: filters.type as any,
      status: filters.status
    })
    coupons.value = response.data
    pagination.total = response.total
  } catch (error: any) {
    ElMessage.error(error.message || '加载优惠券列表失败')
  } finally {
    loading.value = false
  }
}

// 搜索
const handleSearch = () => {
  pagination.current = 1
  loadCoupons()
}

// 重置筛选
const handleReset = () => {
  filters.keyword = undefined
  filters.type = undefined
  filters.status = undefined
  pagination.current = 1
  loadCoupons()
}

// 分页
const handlePageChange = (page: number) => {
  pagination.current = page
  loadCoupons()
}

const handlePageSizeChange = (size: number) => {
  pagination.size = size
  pagination.current = 1
  loadCoupons()
}

// 打开创建弹窗
const openCreateDialog = () => {
  dialogMode.value = 'create'
  formData.value = {
    name: '',
    type: 'FULL_REDUCE',
    thresholdAmount: 0,
    discountValue: 0,
    maxDiscountAmount: undefined,
    totalCount: undefined,
    startTime: '',
    endTime: '',
    description: '',
    status: 1,
    isNewUserOnly: 0,
    isPermanent: 0
  }
  dialogVisible.value = true
}

// 打开编辑弹窗
const openEditDialog = (coupon: Coupon) => {
  dialogMode.value = 'edit'
  currentCoupon.value = coupon
  formData.value = {
    name: coupon.name,
    type: coupon.type,
    thresholdAmount: coupon.thresholdAmount,
    discountValue: coupon.discountValue,
    maxDiscountAmount: coupon.maxDiscountAmount,
    totalCount: coupon.totalCount,
    startTime: coupon.startTime ? coupon.startTime.split('T')[0] : '',
    endTime: coupon.endTime ? coupon.endTime.split('T')[0] : '',
    description: coupon.description || '',
    status: coupon.status,
    isNewUserOnly: coupon.isNewUserOnly,
    isPermanent: coupon.isPermanent || 0
  }
  dialogVisible.value = true
}

// 关闭弹窗
const closeDialog = () => {
  dialogVisible.value = false
}

// 查看详情
const viewCouponDetail = async (coupon: Coupon) => {
  try {
    const detail = await getCouponDetail(coupon.id)
    currentCoupon.value = detail as any
    detailTab.value = 'info'
    detailDialogVisible.value = true
  } catch (error: any) {
    ElMessage.error(error.message || '加载优惠券详情失败')
  }
}

// 切换到领取记录 Tab
const switchToClaimsTab = async () => {
  detailTab.value = 'claims'
  claimsPage.value = 0
  await loadClaims(0)
}

// 加载领取记录
const loadClaims = async (page: number) => {
  if (!currentCoupon.value) return
  claimsLoading.value = true
  try {
    const res = await getCouponClaims(currentCoupon.value.id, { page, size: 20 })
    claims.value = res.data
    claimsTotal.value = res.total
    claimsPage.value = res.page
    claimsTotalPages.value = res.totalPages || 1
  } catch (error: any) {
    ElMessage.error(error.message || '加载领取记录失败')
  } finally {
    claimsLoading.value = false
  }
}

// 获取领取记录状态样式
const getClaimStatusClass = (status: string) => {
  switch (status) {
    case 'UNUSED': return 'status-info'
    case 'USED': return 'status-active'
    case 'EXPIRED': return 'status-inactive'
    default: return ''
  }
}

// 关闭详情弹窗
const closeDetailDialog = () => {
  detailDialogVisible.value = false
}

// 提交表单
const handleSubmit = async () => {
  console.log('提交按钮点击')
  console.log('formData:', formData.value)
  console.log('dialogMode:', dialogMode.value)
  // 验证
  if (!formData.value.name?.trim()) {
    ElMessage.warning('请输入优惠券名称')
    return
  }
  // 根据券类型验证优惠值
  if (formData.value.type === 'FULL_REDUCE') {
    if (!formData.value.discountValue || formData.value.discountValue <= 0) {
      ElMessage.warning('请输入正确的优惠金额')
      return
    }
  } else if (formData.value.type === 'DISCOUNT') {
    if (formData.value.discountValue <= 0 || formData.value.discountValue > 0.9) {
      ElMessage.warning('请输入正确的折扣值（0-90%）')
      return
    }
  }
  if (formData.value.isPermanent !== 1 && (!formData.value.startTime || !formData.value.endTime)) {
    ElMessage.warning('请选择有效期')
    return
  }
  if (formData.value.isPermanent === 1) {
    // 永久有效时清空日期字段
    formData.value.startTime = ''
    formData.value.endTime = ''
  }

  try {
    console.log('开始创建优惠券...')
    if (dialogMode.value === 'create') {
      const result = await createCoupon(formData.value)
      console.log('创建结果:', result)
      ElMessage.success('创建成功')
    } else if (currentCoupon.value) {
      await updateCoupon(currentCoupon.value.id, formData.value)
      ElMessage.success('更新成功')
    }
    closeDialog()
    loadCoupons()
  } catch (error: any) {
    console.error('创建失败:', error)
    ElMessage.error(error.message || '操作失败')
  }
}

// 切换状态
const handleToggleStatus = async (coupon: Coupon) => {
  const newStatus = coupon.status === 1 ? 0 : 1
  const action = newStatus === 1 ? '上架' : '下架'

  try {
    await updateCouponStatus(coupon.id, newStatus)
    ElMessage.success(`${action}成功`)
    loadCoupons()
  } catch (error: any) {
    ElMessage.error(error.message || `${action}失败`)
  }
}

// 格式化价格
const formatPrice = (price: number | undefined): string => {
  if (price === undefined || price === null) return '0'
  return Number(price).toFixed(2)
}

// 格式化日期
const formatDate = (dateStr: string | undefined): string => {
  if (!dateStr) return '-'
  const date = new Date(dateStr)
  return date.toLocaleDateString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  })
}

// 格式化日期时间
const formatDateTime = (dateStr: string | undefined): string => {
  if (!dateStr) return '-'
  const date = new Date(dateStr)
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

// 调整表格高度
const adjustTableHeight = () => {
  const headerHeight = 80
  const filterHeight = 80
  const paginationHeight = 80
  const padding = 40
  tableMaxHeight.value = window.innerHeight - headerHeight - filterHeight - paginationHeight - padding
}

onMounted(() => {
  loadCoupons()
  adjustTableHeight()
  window.addEventListener('resize', adjustTableHeight)
})

onUnmounted(() => {
  window.removeEventListener('resize', adjustTableHeight)
})
</script>

<style scoped>
/* 页面基础样式 - 浅色主题 */
.coupons-page {
  min-height: calc(100vh - 112px);
  display: flex;
  flex-direction: column;
  padding: 20px;
  background: #f8f9fa;
  position: relative;
}

/* 页面标题 */
.page-header {
  margin-bottom: 24px;
}

.page-title {
  font-size: 24px;
  font-weight: 600;
  color: #212529;
  margin: 0 0 8px 0;
}

.page-description {
  font-size: 14px;
  color: #6c757d;
  margin: 0;
}

/* 筛选栏 - 浅色风格 */
.filter-bar {
  background: #ffffff;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 20px;
}

.filter-group {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  align-items: flex-end;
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

/* 按钮样式 - 浅色风格 */
.btn {
  padding: 8px 16px;
  border: 1px solid transparent;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  background: white;
  color: #495057;
}

.btn-primary {
  background: #007bff;
  color: white;
  border-color: #007bff;
}

.btn-primary:hover {
  background: #0056b3;
  border-color: #0056b3;
}

.btn-secondary {
  background: #6c757d;
  color: white;
  border-color: #6c757d;
}

.btn-secondary:hover {
  background: #545b62;
  border-color: #545b62;
}

.btn-create {
  background: #28a745;
  color: white;
  border-color: #28a745;
}

.btn-create:hover {
  background: #218838;
  border-color: #218838;
}

.btn-outline {
  background: white;
  color: #007bff;
  border-color: #007bff;
}

.btn-outline:hover {
  background: #007bff;
  color: white;
}

.btn-success-outline {
  background: white;
  color: #28a745;
  border-color: #28a745;
}

.btn-success-outline:hover {
  background: #28a745;
  color: white;
}

.btn-warning-outline {
  background: white;
  color: #fd7e14;
  border-color: #fd7e14;
}

.btn-warning-outline:hover {
  background: #fd7e14;
  color: white;
}

.btn-sm {
  padding: 4px 8px;
  font-size: 12px;
}

/* 表格容器 - 固定高度 */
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

.coupons-table-wrapper {
  flex: 1;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  background: white;
  min-height: 0;
}

.table-scroll-container {
  flex: 1;
  overflow-y: auto;
  overflow-x: auto;
  min-height: 0;
}

.coupons-table {
  width: 100%;
  border-collapse: collapse;
  background: white;
  table-layout: fixed;
}

.coupons-table th,
.coupons-table td {
  padding: 12px;
  text-align: left;
  border-bottom: 1px solid #e9ecef;
  overflow: hidden;
}

.coupons-table th {
  background: #f8f9fa;
  color: #495057;
  font-weight: 600;
  font-size: 13px;
  white-space: nowrap;
  position: sticky;
  top: 0;
  z-index: 2;
}

/* 文本省略号 */
.text-ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 加载状态和空状态样式 */
.loading-state,
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 60px 20px;
  text-align: center;
  background: white;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  min-height: 200px;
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

.coupons-table td {
  color: #212529;
  font-size: 14px;
}

.coupons-table tbody tr:hover {
  background: #f8f9fa;
}

.coupon-name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.coupon-name {
  font-weight: 500;
  color: #212529;
  max-width: 150px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.new-user-tag {
  font-size: 11px;
  padding: 2px 6px;
  background: #fff3cd;
  color: #856404;
  border-radius: 4px;
  white-space: nowrap;
}

.type-badge {
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
}

.type-full-reduce {
  background: #f8d7da;
  color: #721c24;
}

.type-discount {
  background: #fff3cd;
  color: #856404;
}

.discount-value {
  color: #dc3545;
  font-weight: 500;
}

.threshold-value,
.count-value {
  color: #495057;
}

.date-value {
  color: #495057;
  font-size: 13px;
}

.text-permanent {
  color: #fd7e14;
  font-weight: 500;
}

.status-badge {
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
}

.status-active {
  background: #d4edda;
  color: #155724;
}

.status-inactive {
  background: #f8d7da;
  color: #721c24;
}

.status-info {
  background: #d1ecf1;
  color: #0c5460;
}

.action-buttons {
  display: flex;
  gap: 8px;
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

/* 弹窗表单样式 */
.form-container {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-row {
  display: flex;
  gap: 16px;
}

.form-row .form-group {
  flex: 1;
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.form-label {
  font-size: 14px;
  font-weight: 500;
  color: #495057;
}

.form-label.required::after {
  content: '*';
  color: #dc3545;
  margin-left: 4px;
}

.form-input,
.form-select,
.form-textarea {
  padding: 10px 12px;
  border: 1px solid #ced4da;
  border-radius: 4px;
  font-size: 14px;
  color: #495057;
  background: white;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.form-input:focus,
.form-select:focus,
.form-textarea:focus {
  outline: none;
  border-color: #007bff;
  box-shadow: 0 0 0 2px rgba(0, 123, 255, 0.25);
}

.form-textarea {
  resize: vertical;
  min-height: 80px;
}

.form-checkbox {
  margin-right: 8px;
  cursor: pointer;
}

.form-hint {
  font-size: 12px;
  color: #6c757d;
  margin: 4px 0 0 0;
}

.input-with-suffix {
  position: relative;
}

.input-suffix {
  position: absolute;
  right: 12px;
  top: 50%;
  transform: translateY(-50%);
  color: #6c757d;
  font-size: 12px;
}

/* 折扣滑块样式 */
.slider-section {
  margin-bottom: 20px;
}

/* Element Plus 滑块样式覆盖 */
.slider-container {
  padding: 12px 8px;
  background: #f8f9fa;
  border-radius: 8px;
  border: 1px solid #e9ecef;
}

.slider-container .el-slider__runway {
  background: #fff !important;
  box-shadow: inset 0 0 0 2px #333 !important;
  height: 10px !important;
  border-radius: 5px !important;
}

.discount-el-slider {
  width: 80%;
  margin: 0 auto;
}

.slider-container .el-slider__bar {
  background: #007bff !important;
  height: 10px !important;
  border-radius: 5px 0 0 5px !important;
}

.slider-container .el-slider__button-wrapper {
  top: -9px !important;
}

.slider-container .el-slider__button {
  width: 24px !important;
  height: 24px !important;
  border: none !important;
  background: white !important;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.25) !important;
  border-radius: 50% !important;
}

.slider-header {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-bottom: 16px;
}

.slider-value {
  font-size: 28px;
  font-weight: 700;
  color: #e74c3c;
  background: linear-gradient(135deg, #e74c3c, #c0392b);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}

.slider-desc {
  font-size: 13px;
  color: #6c757d;
  background: #fff;
  padding: 4px 10px;
  border-radius: 12px;
  border: 1px solid #dee2e6;
}

.slider-labels {
  display: flex;
  justify-content: space-between;
  margin-top: 10px;
  font-size: 12px;
  font-weight: 500;
}

.slider-labels span:first-child {
  color: #27ae60;
}

.slider-labels span:last-child {
  color: #e74c3c;
}

.date-range-input {
  display: flex;
  align-items: center;
  gap: 8px;
}

.date-separator {
  color: #6c757d;
}

/* 详情弹窗样式 */
.detail-tabs {
  display: flex;
  border-bottom: 1px solid #e9ecef;
  margin-bottom: 20px;
}

.detail-tab {
  background: none;
  border: none;
  color: #6c757d;
  font-size: 14px;
  padding: 12px 20px;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  transition: all 0.2s;
  margin-bottom: -1px;
}

.detail-tab:hover {
  color: #495057;
}

.detail-tab.active {
  color: #007bff;
  border-bottom-color: #007bff;
  font-weight: 500;
}

.detail-content {
  padding: 0 4px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
}

.detail-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.detail-item.full-width {
  grid-column: 1 / -1;
}

.detail-label {
  font-size: 13px;
  font-weight: 500;
  color: #6c757d;
}

.detail-value {
  font-size: 14px;
  color: #212529;
}

.discount-text {
  color: #dc3545;
  font-weight: 500;
}

/* 领取记录样式 */
.claims-content {
  padding: 0 4px;
}

.claims-summary {
  padding: 8px 0 16px;
  font-size: 14px;
  color: #6c757d;
}

.claims-table-wrapper {
  max-height: 350px;
  overflow-y: auto;
  border: 1px solid #e9ecef;
  border-radius: 4px;
}

.claims-table {
  width: 100%;
  border-collapse: collapse;
}

.claims-table th,
.claims-table td {
  padding: 10px 12px;
  text-align: left;
  border-bottom: 1px solid #e9ecef;
}

.claims-table th {
  background: #f8f9fa;
  color: #495057;
  font-weight: 600;
  font-size: 13px;
  position: sticky;
  top: 0;
}

.claims-table td {
  color: #212529;
  font-size: 13px;
}

.claims-table tbody tr:hover {
  background: #f8f9fa;
}

.claims-pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 16px 0 0;
}

.pagination-info {
  color: #6c757d;
  font-size: 13px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .coupons-page {
    padding: 16px;
  }

  .filter-group {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-item.search-item {
    min-width: auto;
  }

  .detail-grid {
    grid-template-columns: 1fr;
  }

  .form-row {
    flex-direction: column;
  }

  .pagination-fixed {
    left: 0;
    width: 100vw;
  }
}
</style>
