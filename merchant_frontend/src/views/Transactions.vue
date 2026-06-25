<template>
  <div class="transactions">
    <!-- 统计卡片 -->
    <div class="stats-cards">
      <el-row :gutter="20">
        <el-col :span="6">
          <el-card class="stat-card">
            <div class="stat-content">
              <div class="stat-icon">
                <el-icon size="32" color="#409EFF"><Money /></el-icon>
              </div>
              <div class="stat-info">
                <div class="stat-value">¥{{ summary.total_sales?.toFixed(2) || '0.00' }}</div>
                <div class="stat-label">总销售额</div>
              </div>
            </div>
          </el-card>
        </el-col>

        <el-col :span="6">
          <el-card class="stat-card">
            <div class="stat-content">
              <div class="stat-icon">
                <el-icon size="32" color="#67C23A"><DocumentChecked /></el-icon>
              </div>
              <div class="stat-info">
                <div class="stat-value">{{ summary.order_count || 0 }}</div>
                <div class="stat-label">订单数量</div>
              </div>
            </div>
          </el-card>
        </el-col>

        <el-col :span="6">
          <el-card class="stat-card">
            <div class="stat-content">
              <div class="stat-icon">
                <el-icon size="32" color="#E6A23C"><TrendCharts /></el-icon>
              </div>
              <div class="stat-info">
                <div class="stat-value">¥{{ summary.avg_order_value?.toFixed(2) || '0.00' }}</div>
                <div class="stat-label">平均客单价</div>
              </div>
            </div>
          </el-card>
        </el-col>

        <el-col :span="6">
          <el-card class="stat-card">
            <div class="stat-content">
              <div class="stat-icon">
                <el-icon size="32" color="#F56C6C"><ShoppingCart /></el-icon>
              </div>
              <div class="stat-info">
                <div class="stat-value">{{ transactions.length }}</div>
                <div class="stat-label">交易记录</div>
              </div>
            </div>
          </el-card>
        </el-col>
      </el-row>
    </div>

    <el-card style="margin-top: 20px; width: 100%;">
      <template #header>
        <div class="card-header">
          <span>交易流水</span>
          <div class="date-filters">
            <el-date-picker
              v-model="dateRange"
              type="daterange"
              range-separator="至"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              format="YYYY-MM-DD"
              value-format="YYYY-MM-DD"
              @change="handleDateChange"
              style="margin-right: 10px;"
            />
            <el-button type="primary" @click="loadTransactions">
              <el-icon><Search /></el-icon>
              查询
            </el-button>
          </div>
        </div>
      </template>

      <el-table
        :data="transactions"
        style="width: 100%; table-layout: fixed;"
        height="540"
        :loading="loading"
        empty-text="暂无交易数据"
        stripe
      >
        <el-table-column prop="order_no" label="订单号" min-width="18%">
          <template #default="scope">
            <span class="order-no">{{ scope.row.order_no }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="product_title" label="商品名称" min-width="14%" show-overflow-tooltip />

        <el-table-column label="数量×单价" min-width="10%">
          <template #default="scope">
            <span>{{ scope.row.quantity }} × ¥{{ scope.row.unit_price }}</span>
          </template>
        </el-table-column>

        <el-table-column label="小计" min-width="8%">
          <template #default="scope">
            <span class="amount">¥{{ scope.row.total_price }}</span>
          </template>
        </el-table-column>

        <el-table-column label="订单总金额" min-width="10%">
          <template #default="scope">
            <span class="total-amount">¥{{ scope.row.total_amount }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="status" label="订单状态" min-width="10%">
          <template #default="scope">
            <el-tag :type="getStatusType(scope.row.status)">
              {{ getStatusText(scope.row.status) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column prop="payment_method" label="支付方式" min-width="12%">
          <template #default="scope">
            <span>{{ getPaymentMethodText(scope.row.payment_method) }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="created_at" label="交易时间" min-width="18%">
          <template #default="scope">
            {{ formatDate(scope.row.created_at) }}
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
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Money,
  DocumentChecked,
  TrendCharts,
  ShoppingCart,
  Search
} from '@element-plus/icons-vue'
import { transactionApi, type Transaction, type TransactionSummary } from '../api/transaction'

const transactions = ref<Transaction[]>([])
const summary = ref<TransactionSummary>({
  total_sales: 0,
  order_count: 0,
  avg_order_value: 0
})

const loading = ref(false)
const dateRange = ref<string[]>([])
const currentPage = ref(1)
const pageSize = ref(20)
const total = ref(0)

const formatDate = (dateString: string) => {
  if (!dateString) return '-'
  return new Date(dateString).toLocaleString('zh-CN')
}

const getStatusType = (status: string) => {
  switch (status) {
    case 'PENDING': return 'warning'
    case 'PENDING_SHIPPED': return 'warning'
    case 'PAID': return 'success'
    case 'SHIPPED': return 'primary'
    case 'DELIVERED': return 'info'
    case 'COMPLETED': return 'success'
    case 'CANCELLED': return 'info'
    case 'REFUNDED': return 'success'
    case 'REFUND_PENDING': return 'warning'
    case 'REFUND_REJECTED': return 'danger'
    case 'PARTIAL_REFUND_COMPLETED': return 'primary'
    case 'EXPIRED': return 'info'
    default: return ''
  }
}

const getStatusText = (status: string) => {
  switch (status) {
    case 'PENDING': return '待支付'
    case 'PENDING_SHIPPED': return '待发货'
    case 'PAID': return '已支付'
    case 'SHIPPED': return '已发货'
    case 'DELIVERED': return '已送达'
    case 'COMPLETED': return '已完成'
    case 'CANCELLED': return '已取消'
    case 'REFUNDED': return '已退款'
    case 'REFUND_PENDING': return '退款中'
    case 'REFUND_REJECTED': return '拒绝退款'
    case 'PARTIAL_REFUND_COMPLETED': return '部分退款完成'
    case 'EXPIRED': return '已过期'
    default: return status
  }
}

const getPaymentMethodText = (method?: string) => {
  if (!method) return '-'
  switch (method) {
    case 'WECHAT': return '微信支付'
    case 'ALIPAY': return '支付宝'
    case 'MOCK': return '模拟支付'
    default: return method
  }
}

const handleDateChange = () => {
  currentPage.value = 1
}

const handleSizeChange = (newSize: number) => {
  pageSize.value = newSize
  currentPage.value = 1
  loadTransactions()
}

const handleCurrentChange = (newPage: number) => {
  currentPage.value = newPage
  loadTransactions()
}

const loadTransactions = async () => {
  loading.value = true
  try {
    const params: any = {
      page: currentPage.value - 1,
      size: pageSize.value
    }

    if (dateRange.value && dateRange.value.length === 2) {
      params.startDate = dateRange.value[0]
      params.endDate = dateRange.value[1]
    }

    const [transactionsResponse, summaryResponse] = await Promise.all([
      transactionApi.getTransactions(params),
      transactionApi.getTransactionSummary(params)
    ])

    transactions.value = transactionsResponse.transactions
    total.value = transactionsResponse.total
    summary.value = summaryResponse
  } catch (error: any) {
    ElMessage.error(error.response?.data?.error || '加载交易数据失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  // 立即加载交易数据（用户最关心）
  loadTransactions()

  // 延迟加载统计信息（如果有单独的统计API）
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
      // 可以在这里加载额外统计数据，如果需要的话
    }, { timeout: 1000 })
  }
})
</script>

<style scoped>
.transactions {
  width: 100%;
  max-width: 100%;
  margin: 0 auto;
}

.stats-cards {
  margin-bottom: 20px;
}

.stat-card {
  height: 100px;
}

.stat-content {
  display: flex;
  align-items: center;
  gap: 16px;
  height: 100%;
}

.stat-icon {
  flex-shrink: 0;
}

.stat-info {
  flex: 1;
}

.stat-value {
  font-size: 24px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 4px;
}

.stat-label {
  font-size: 14px;
  color: #909399;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.date-filters {
  display: flex;
  align-items: center;
}

.order-no {
  font-family: monospace;
  font-size: 12px;
  color: #409EFF;
}

.amount {
  font-weight: 600;
  color: #67C23A;
}

.total-amount {
  font-weight: 600;
  color: #F56C6C;
  font-size: 16px;
}

/* 确保表格滚动条正常显示 */
.el-table {
  overflow: hidden;
}

.el-table__body-wrapper {
  overflow-y: auto !important;
}

.pagination {
  margin-top: 20px;
  display: flex;
  justify-content: center;
}
</style>