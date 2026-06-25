<template>
  <div class="application-list">
    <!-- 加载状态 -->
    <div v-if="loading" class="loading-state">
      <div class="spinner"></div>
      <p>加载中...</p>
    </div>

    <!-- 无数据状态 -->
    <div v-else-if="!applications || applications.length === 0" class="empty-state">
      <div class="empty-icon">📋</div>
      <h3 class="empty-title">暂无申请数据</h3>
      <p class="empty-description">当前没有符合条件的商家申请</p>
    </div>

    <!-- 数据表格 -->
    <div v-else class="table-container">
      <table class="application-table" role="table" aria-label="商家申请列表">
        <caption class="sr-only">商家申请列表，共 {{ applications.length }} 条记录</caption>
        <thead>
          <tr role="row">
            <th scope="col" class="col-applicant">申请人</th>
            <th scope="col" class="col-store">店铺名称</th>
            <th scope="col" class="col-type">商家类型</th>
            <th scope="col" class="col-phone">联系电话</th>
            <th scope="col" class="col-status">申请状态</th>
            <th scope="col" class="col-date">提交时间</th>
            <th scope="col" class="col-reviewer">分配审核员</th>
            <th scope="col" class="col-actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="application in applications"
            :key="application.id"
            role="row"
            class="table-row"
          >
            <td class="col-applicant">{{ application.contactName || '未知' }}</td>
            <td class="col-store">{{ application.storeName || '-' }}</td>
            <td class="col-type">
              <span class="type-badge" :class="`type-${application.merchantType.toLowerCase()}`">
                {{ getMerchantTypeText(application.merchantType) }}
              </span>
            </td>
            <td class="col-phone">{{ application.contactPhone || '-' }}</td>
            <td class="col-status">
              <span class="status-badge" :class="`status-${application.status.toLowerCase()}`">
                {{ getStatusText(application.status) }}
              </span>
            </td>
            <td class="col-date">{{ formatDateTime(application.submittedAt) }}</td>
            <td class="col-reviewer">{{ application.assignedReviewerId ? `审核员${application.assignedReviewerId}` : '-' }}</td>
            <td class="col-actions">
              <div class="action-buttons">
                <button
                  type="button"
                  class="btn btn-sm btn-outline"
                  @click="handleView(application)"
                  aria-label="查看详情"
                >
                  查看
                </button>
                <button
                  v-if="canApprove && application.status === 'PLATFORM_REVIEW'"
                  type="button"
                  class="btn btn-sm btn-success"
                  @click="handleApprove(application)"
                  aria-label="通过申请"
                >
                  通过
                </button>
                <button
                  v-if="canApprove && application.status === 'PLATFORM_REVIEW'"
                  type="button"
                  class="btn btn-sm btn-danger"
                  @click="handleReject(application)"
                  aria-label="拒绝申请"
                >
                  拒绝
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <!-- 插槽：表格底部区域（用于放置分页） -->
    <div class="table-footer-slot" aria-hidden="false">
      <slot name="pagination"></slot>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ShopApplication } from '../api/shopApplications'

interface Props {
  applications: ShopApplication[]
  loading: boolean
  canApprove: boolean
}

const props = defineProps<Props>()

const emit = defineEmits<{
  view: [application: ShopApplication]
  approve: [application: ShopApplication]
  reject: [application: ShopApplication]
}>()

// 工具函数
const getMerchantTypeText = (type: string) => {
  const typeMap: Record<string, string> = {
    'COMPANY': '企业',
    'SOLE_PROPRIETOR': '个体工商户',
    'INDIVIDUAL': '个人'
  }
  return typeMap[type] || type
}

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
  return statusMap[status] || status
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
const handleView = (application: ShopApplication) => {
  emit('view', application)
}

const handleApprove = (application: ShopApplication) => {
  emit('approve', application)
}

const handleReject = (application: ShopApplication) => {
  emit('reject', application)
}
</script>

<style scoped>
.application-list {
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

.table-container {
  overflow-x: auto;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  background: white;
}

.application-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.application-table th,
.application-table td {
  padding: 12px 16px;
  text-align: left;
  border-bottom: 1px solid #e9ecef;
}

.application-table th {
  background: #f8f9fa;
  font-weight: 600;
  color: #495057;
  white-space: nowrap;
}

.application-table tbody tr:hover {
  background: #f8f9fa;
}

.table-row:last-child td {
  border-bottom: none;
}

/* 列宽设置 */
.col-applicant { width: 150px; }
.col-store { width: 180px; }
.col-type { width: 120px; }
.col-phone { width: 130px; }
.col-status { width: 100px; }
.col-date { width: 160px; }
.col-reviewer { width: 120px; }
.col-actions { width: 180px; }

/* 状态和类型徽章 */
.type-badge,
.status-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 12px;
  font-weight: 500;
}

.type-company { background: #e3f2fd; color: #1976d2; }
.type-sole_proprietor { background: #e8f5e8; color: #388e3c; }
.type-individual { background: #fff3e0; color: #f57c00; }

.status-draft { background: #f5f5f5; color: #616161; }
.status-submitted { background: #e3f2fd; color: #1976d2; }
.status-platform_review { background: #fff3e0; color: #f57c00; }
.status-account_verification { background: #e3f2fd; color: #1976d2; }
.status-approved { background: #e8f5e8; color: #388e3c; }
.status-rejected { background: #ffebee; color: #d32f2f; }
.status-cancelled { background: #f5f5f5; color: #616161; }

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
  .col-applicant,
  .col-store,
  .col-reviewer {
    width: 120px;
  }

  .col-actions {
    width: 140px;
  }
}

@media (max-width: 768px) {
  .application-table {
    font-size: 12px;
  }

  .application-table th,
  .application-table td {
    padding: 8px 12px;
  }

  .col-date,
  .col-reviewer {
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