<template>
  <div class="refund-list">
    <div class="page-header">
      <h2>退款管理</h2>
      <div class="header-actions">
        <el-select v-model="filterStatus" placeholder="筛选状态" clearable @change="loadRefunds" class="status-select">
          <el-option label="待处理" value="PENDING"></el-option>
          <el-option label="处理中" value="PROCESSING"></el-option>
          <el-option label="自动同意" value="AUTO_APPROVED"></el-option>
          <el-option label="已同意" value="APPROVED"></el-option>
          <el-option label="已拒绝" value="REJECTED"></el-option>
          <el-option label="已完成" value="COMPLETED"></el-option>
          <el-option label="全部" value=""></el-option>
        </el-select>
        <el-button type="primary" @click="loadRefunds">刷新</el-button>
      </div>
    </div>

    <el-card>
      <div class="table-container">
        <el-table :data="refunds" v-loading="loading" style="width: 100%" height="100%">
        <el-table-column prop="id" label="退款ID" width="80"></el-table-column>
        <el-table-column prop="order_no" label="订单号" width="180"></el-table-column>
        <el-table-column label="退款范围" width="100">
          <template #default="{ row }">
            <el-tag :type="row.refund_scope === 'FULL' ? 'info' : 'primary'" size="small">
              {{ row.refund_scope === 'FULL' ? '整单退款' : '部分退款' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="退款金额" width="120">
          <template #default="{ row }">
            <span class="amount">¥{{ formatAmount(row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="待审批商品" width="120">
          <template #default="{ row }">
            <span class="pending-items">{{ getPendingItemCount(row) }}个</span>
          </template>
        </el-table-column>
        <el-table-column prop="user_id" label="用户ID" width="100"></el-table-column>
        <el-table-column prop="reason" label="退款原因" min-width="150">
          <template #default="{ row }">
            <el-tooltip :content="row.reason || '无'" placement="top">
              <span class="reason-text">{{ row.reason || '无' }}</span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column prop="deadline" label="处理截止" width="120">
          <template #default="{ row }">
            <span :class="{'text-warning': isUrgent(row.deadline)}">
              {{ formatDate(row.deadline) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="120">
          <template #default="{ row }">
            <!-- 如果有商品信息，使用计算后的显示状态 -->
            <el-tag v-if="row._items && row._items.length > 0" :type="getDisplayStatusType(row, row._items)">
              {{ getDisplayStatusName(row, row._items) }}
            </el-tag>
            <el-tag v-else :type="getStatusType(row.status)">
              {{ getStatusName(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="created_at" label="申请时间" width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.created_at) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="canApprove(row.status)"
              type="primary"
              size="small"
              @click="viewDetail(row)"
            >
              审批
            </el-button>
            <el-button
              v-else
              type="info"
              size="small"
              @click="viewDetail(row)"
            >
              查看
            </el-button>
          </template>
        </el-table-column>
        </el-table>
      </div>

      <div class="pagination-container">
        <el-pagination
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @size-change="loadRefunds"
          @current-change="loadRefunds"
        >
        </el-pagination>
      </div>
    </el-card>

    <!-- 退款详情对话框 -->
    <el-dialog
      v-model="detailDialogVisible"
      :title="isPending ? '退款审批' : '退款详情'"
      width="900px"
    >
      <div class="refund-detail" v-if="currentRefund">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="退款ID">{{ currentRefund.id }}</el-descriptions-item>
          <el-descriptions-item label="订单号">{{ currentRefund.order_no }}</el-descriptions-item>
          <el-descriptions-item label="用户ID">{{ currentRefund.user_id }}</el-descriptions-item>
          <el-descriptions-item label="退款金额">
            <span class="amount">¥{{ formatAmount(currentRefund.amount) }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="退款范围">
            <el-tag :type="currentRefund.refund_scope === 'FULL' ? 'info' : 'primary'" size="small">
              {{ currentRefund.refund_scope === 'FULL' ? '整单退款' : '部分退款' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="处理截止时间">
            <span :class="{'text-warning': isUrgent(currentRefund.deadline)}">
              {{ formatDateTime(currentRefund.deadline) }}
            </span>
            <span v-if="isUrgent(currentRefund.deadline)" class="urgent-badge">即将自动同意</span>
          </el-descriptions-item>
          <el-descriptions-item label="退款原因" :span="2">
            {{ currentRefund.reason || '无' }}
          </el-descriptions-item>
          <el-descriptions-item label="状态">
            <!-- 如果有商品信息，使用计算后的显示状态 -->
            <el-tag v-if="refundItems && refundItems.length > 0" :type="getDisplayStatusType(currentRefund, refundItems)">
              {{ getDisplayStatusName(currentRefund, refundItems) }}
            </el-tag>
            <el-tag v-else :type="getStatusType(currentRefund.status)">
              {{ getStatusName(currentRefund.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="申请时间">
            {{ formatDateTime(currentRefund.created_at) }}
          </el-descriptions-item>
          <el-descriptions-item v-if="currentRefund.reject_reason" label="拒绝原因" :span="2">
            <span class="reject-reason">{{ currentRefund.reject_reason }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <!-- 退款商品明细列表 -->
        <div class="items-section" v-if="refundItems.length > 0">
          <h4>退款商品明细</h4>
          <el-table :data="refundItems" style="width: 100%" size="small">
            <el-table-column prop="product_title" label="商品名称" min-width="150">
              <template #default="{ row }">
                <span>{{ row.product_title || '商品' }}</span>
                <br/>
                <span class="sku-text" v-if="row.sku_attrs">{{ row.sku_attrs }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="quantity" label="数量" width="80"></el-table-column>
            <el-table-column label="金额" width="100">
              <template #default="{ row }">
                ¥{{ formatAmount(row.subtotal) }}
              </template>
            </el-table-column>
            <el-table-column prop="refund_status" label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="getItemStatusType(row.refund_status)" size="small">
                  {{ getItemStatusName(row.refund_status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column v-if="isPending" label="操作" width="100">
              <template #default="{ row, $index }">
                <el-checkbox
                  v-if="row.refund_status === 'PENDING'"
                  v-model="selectedItems"
                  :label="row.id"
                  @change="handleItemSelect"
                >
                  选择
                </el-checkbox>
                <span v-else class="text-muted">
                  {{ getItemStatusName(row.refund_status) }}
                </span>
              </template>
            </el-table-column>
          </el-table>
          <div class="items-summary" v-if="isPending">
            <span>已选择 {{ selectedItems.length }} 个商品</span>
            <el-button size="small" @click="selectAllPendingItems">全选待审批</el-button>
            <el-button size="small" @click="clearSelection">清空</el-button>
          </div>
        </div>

        <!-- 审批操作区域 -->
        <div class="approval-actions" v-if="isPending">
          <el-divider content-position="center">审批操作</el-divider>

          <div class="action-buttons">
            <el-button type="success" size="large" @click="approveSelectedItems" :loading="approving" :disabled="selectedItems.length === 0">
              同意选中商品退款 ({{ selectedItems.length }})
            </el-button>
            <el-button type="danger" size="large" @click="showRejectDialog" :disabled="selectedItems.length === 0">
              拒绝选中商品 ({{ selectedItems.length }})
            </el-button>
            <el-button type="warning" size="large" @click="approveAllItems" :loading="approvingAll">
              一键同意全部
            </el-button>
          </div>
        </div>
      </div>

      <!-- 拒绝退款对话框 -->
      <el-dialog
        v-model="rejectDialogVisible"
        title="拒绝退款"
        width="400px"
        append-to-body
      >
        <el-form :model="rejectForm" label-width="80px">
          <el-form-item label="拒绝原因" required>
            <el-input
              v-model="rejectForm.rejectReason"
              type="textarea"
              :rows="4"
              placeholder="请输入拒绝原因"
              maxlength="500"
              show-word-limit
            ></el-input>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="rejectDialogVisible = false">取消</el-button>
          <el-button type="danger" @click="rejectSelectedItems" :loading="rejecting">
            确认拒绝
          </el-button>
        </template>
      </el-dialog>
    </el-dialog>
  </div>
</template>

<script>
import axios from 'axios';

export default {
  name: 'RefundList',
  data() {
    return {
      loading: false,
      refunds: [],
      refundItems: [],  // 当前退款申请的商品明细
      currentPage: 1,
      pageSize: 10,
      total: 0,
      filterStatus: '',
      detailDialogVisible: false,
      currentRefund: null,
      isPending: false,
      approving: false,
      approvingAll: false,
      rejecting: false,
      rejectDialogVisible: false,
      selectedItems: [],  // 选中的商品ID列表
      rejectForm: {
        rejectReason: ''
      }
    };
  },
  mounted() {
    // 立即加载退款数据（用户最关心）
    this.loadRefunds()
  },
  methods: {
    async loadRefunds() {
      this.loading = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const params = new URLSearchParams();
        // 后端 page 从 0 开始，前端 currentPage 从 1 开始，所以减 1
        params.append('page', this.currentPage - 1);
        params.append('size', this.pageSize);
        if (this.filterStatus) {
          params.append('status', this.filterStatus);
        }

        const response = await axios.get(`/api/refunds`, {
          headers: { Authorization: `Bearer ${token}` },
          params
        });

        if (response.data && response.data.refundRequests) {
          this.refunds = response.data.refundRequests;
          this.total = response.data.total;
        }
      } catch (error) {
        console.error('加载退款列表失败:', error);
        this.$message.error('加载退款列表失败');
      } finally {
        this.loading = false;
      }
    },
    async viewDetail(refund) {
      this.currentRefund = refund;
      this.isPending = this.canApprove(refund.status);
      this.selectedItems = [];
      this.refundItems = [];

      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.get(`/api/refunds/${refund.id}`, {
          headers: { Authorization: `Bearer ${token}` }
        });

        if (response.data && response.data.items) {
          this.refundItems = response.data.items;
          // 将商品信息存储到 refund 对象中，供模板使用
          this.currentRefund._items = response.data.items;
        }
      } catch (error) {
        console.error('加载退款详情失败:', error);
        this.$message.error('加载退款详情失败');
      }

      this.detailDialogVisible = true;
    },
    handleItemSelect() {
      // 处理商品选择变化
    },
    selectAllPendingItems() {
      this.selectedItems = this.refundItems
        .filter(item => item.refund_status === 'PENDING')
        .map(item => item.id);
    },
    clearSelection() {
      this.selectedItems = [];
    },
    async approveSelectedItems() {
      if (!this.currentRefund || this.selectedItems.length === 0) return;

      this.approving = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.post(
          `/api/refunds/${this.currentRefund.id}/approve`,
          { itemIds: this.selectedItems },
          { headers: { Authorization: `Bearer ${token}` } }
        );

        if (response.data && response.data.success) {
          this.$message.success('退款已同意');
          this.detailDialogVisible = false;
          this.loadRefunds();
        } else {
          this.$message.error(response.data?.error || '操作失败');
        }
      } catch (error) {
        console.error('同意退款失败:', error);
        this.$message.error(error.response?.data?.error || '同意退款失败');
      } finally {
        this.approving = false;
      }
    },
    async approveAllItems() {
      if (!this.currentRefund) return;

      this.approvingAll = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.post(
          `/api/refunds/${this.currentRefund.id}/approve`,
          {},
          { headers: { Authorization: `Bearer ${token}` } }
        );

        if (response.data && response.data.success) {
          this.$message.success('所有商品退款已同意');
          this.detailDialogVisible = false;
          this.loadRefunds();
        } else {
          this.$message.error(response.data?.error || '操作失败');
        }
      } catch (error) {
        console.error('同意全部退款失败:', error);
        this.$message.error(error.response?.data?.error || '同意退款失败');
      } finally {
        this.approvingAll = false;
      }
    },
    showRejectDialog() {
      this.rejectForm.rejectReason = '';
      this.rejectDialogVisible = true;
    },
    async rejectSelectedItems() {
      if (!this.rejectForm.rejectReason.trim()) {
        this.$message.warning('请输入拒绝原因');
        return;
      }

      if (!this.currentRefund || this.selectedItems.length === 0) return;

      this.rejecting = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.post(
          `/api/refunds/${this.currentRefund.id}/reject`,
          {
            rejectReason: this.rejectForm.rejectReason,
            itemIds: this.selectedItems
          },
          { headers: { Authorization: `Bearer ${token}` } }
        );

        if (response.data && response.data.success) {
          this.$message.success('已拒绝选中商品的退款申请');
          this.rejectDialogVisible = false;
          this.detailDialogVisible = false;
          this.loadRefunds();
        } else {
          this.$message.error(response.data?.error || '操作失败');
        }
      } catch (error) {
        console.error('拒绝退款失败:', error);
        this.$message.error(error.response?.data?.error || '拒绝退款失败');
      } finally {
        this.rejecting = false;
      }
    },
    getPendingItemCount(refund) {
      // 直接使用后端返回的 pending_item_count 字段
      if (refund && refund.pending_item_count !== undefined) {
        return refund.pending_item_count;
      }
      return '-';
    },
    canApprove(status) {
      // 允许 PENDING、PROCESSING 和 AUTO_APPROVED 状态的退款进行审批
      // AUTO_APPROVED 状态的退款需要商家确认后才能生效
      return status === 'PENDING' || status === 'PROCESSING' || status === 'AUTO_APPROVED';
    },
    isUrgent(deadline) {
      if (!deadline) return false;
      const deadlineTime = new Date(deadline).getTime();
      const now = new Date().getTime();
      const oneDay = 24 * 60 * 60 * 1000;
      return deadlineTime - now < oneDay;  // 24小时内
    },
    formatAmount(amount) {
      if (!amount) return '0.00';
      return parseFloat(amount).toFixed(2);
    },
    formatDateTime(dateTime) {
      if (!dateTime) return '-';
      return new Date(dateTime).toLocaleString('zh-CN');
    },
    formatDate(dateTime) {
      if (!dateTime) return '-';
      return new Date(dateTime).toLocaleDateString('zh-CN');
    },
    getStatusType(status) {
      const statusMap = {
        'PENDING': 'warning',
        'PROCESSING': 'info',
        'AUTO_APPROVED': 'success',  // 自动同意
        'COMPLETED': 'success',
        'APPROVED': 'success',  // 审批同意
        'REJECTED': 'danger'    // 审批拒绝
      };
      return statusMap[status] || 'info';
    },
    getStatusName(status) {
      const statusMap = {
        'PENDING': '待处理',
        'PROCESSING': '处理中',
        'AUTO_APPROVED': '自动同意',  // 7天自动同意
        'COMPLETED': '已完成',
        'APPROVED': '已同意',   // 商家已同意，等待退货/退款
        'REJECTED': '已拒绝'    // 商家已拒绝
      };
      return statusMap[status] || status;
    },
    /**
     * 获取退款申请的显示状态
     * 根据退款商品的实际状态计算
     */
    getDisplayStatusName(refund, items) {
      const status = refund.status;

      // 如果状态不是处理中，直接返回原始状态
      if (status !== 'PROCESSING') {
        return this.getStatusName(status);
      }

      // 如果没有商品信息，返回原始状态
      if (!items || items.length === 0) {
        return '处理中';
      }

      // 检查是否有待处理的商品
      const hasPending = items.some(item => item.refund_status === 'PENDING');

      if (hasPending) {
        return '处理中'; // 仍有待处理的商品
      } else {
        return '已处理'; // 全部处理完成
      }
    },
    /**
     * 获取退款申请的显示状态类型
     */
    getDisplayStatusType(refund, items) {
      const displayStatus = this.getDisplayStatusName(refund, items);

      const typeMap = {
        '待处理': 'warning',
        '处理中': 'info',
        '已处理': 'success',
        '已完成': 'success',  // 退款完成
        '已同意': 'success', // 商家已同意
        '已拒绝': 'danger'  // 商家已拒绝
      };

      return typeMap[displayStatus] || 'info';
    },
    getItemStatusType(status) {
      const statusMap = {
        'PENDING': 'warning',
        'APPROVED': 'success',
        'REJECTED': 'danger',
        'REFUNDED': 'info'
      };
      return statusMap[status] || 'info';
    },
    getItemStatusName(status) {
      const statusMap = {
        'PENDING': '待审批',
        'APPROVED': '已同意',
        'REJECTED': '已拒绝',
        'REFUNDED': '已退款'
      };
      return statusMap[status] || status;
    }
  }
};
</script>

<style scoped>
.refund-list {
  padding: 20px;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 0;
  font-size: 24px;
  color: #303133;
}

.header-actions {
  display: flex;
  gap: 10px;
  align-items: center;
}

.header-actions .status-select {
  width: 140px;
}

.reason-text {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  text-overflow: ellipsis;
}

.amount {
  font-size: 18px;
  font-weight: bold;
  color: #f56c6c;
}

.reject-reason {
  color: #f56c6c;
}

.pending-items {
  color: #e6a23c;
  font-weight: bold;
}

.text-warning {
  color: #e6a23c;
  font-weight: bold;
}

.urgent-badge {
  display: inline-block;
  padding: 2px 8px;
  background: #f56c6c;
  color: white;
  border-radius: 4px;
  font-size: 12px;
  margin-left: 8px;
}

.text-muted {
  color: #909399;
  font-size: 12px;
}

.sku-text {
  font-size: 12px;
  color: #909399;
}

.items-section {
  margin-top: 20px;
  padding: 15px;
  background: #f5f7fa;
  border-radius: 4px;
}

.items-section h4 {
  margin: 0 0 15px 0;
  color: #303133;
}

.items-summary {
  margin-top: 15px;
  display: flex;
  align-items: center;
  gap: 15px;
}

.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: center;
}

.table-container {
  height: calc(100vh - 280px);
  min-height: 400px;
}

.approval-actions {
  margin-top: 20px;
}

.action-buttons {
  display: flex;
  justify-content: center;
  gap: 20px;
}

.refund-detail {
  padding: 10px 0;
}
</style>
