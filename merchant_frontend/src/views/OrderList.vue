<template>
  <div class="order-list">
    <div class="page-header">
      <h2>订单管理</h2>
      <div class="header-actions">
        <el-select v-model="filterStatus" placeholder="发货状态" clearable @change="loadOrders" class="status-select">
          <el-option label="全部" value=""></el-option>
          <el-option label="待发货" value="PENDING"></el-option>
          <el-option label="已发货" value="SHIPPED"></el-option>
          <el-option label="已送达" value="DELIVERED"></el-option>
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          format="YYYY-MM-DD"
          value-format="YYYY-MM-DD"
          @change="loadOrders"
          class="date-picker"
        />
        <el-button type="primary" @click="loadOrders">刷新</el-button>
      </div>
    </div>

    <!-- 统计卡片 -->
    <div class="stats-cards">
      <el-card class="stats-card">
        <div class="stats-content">
          <div class="stats-label">订单总数</div>
          <div class="stats-value">{{ stats.orderCount || 0 }}</div>
        </div>
      </el-card>
      <el-card class="stats-card">
        <div class="stats-content">
          <div class="stats-label">商品总数</div>
          <div class="stats-value">{{ stats.itemCount || 0 }}</div>
        </div>
      </el-card>
      <el-card class="stats-card">
        <div class="stats-content">
          <div class="stats-label">销售总额</div>
          <div class="stats-value amount">¥{{ formatAmount(stats.totalAmount) }}</div>
        </div>
      </el-card>
      <el-card class="stats-card warning">
        <div class="stats-content">
          <div class="stats-label">待发货</div>
          <div class="stats-value">{{ stats.pendingShipCount || 0 }}</div>
        </div>
      </el-card>
    </div>

    <el-card>
      <div class="table-container">
        <el-table :data="orders" v-loading="loading" style="width: 100%; table-layout: fixed;" height="100%">
          <el-table-column prop="order_id" label="订单ID" width="100"></el-table-column>
          <el-table-column prop="order_no" label="订单号" width="200">
            <template #default="{ row }">
              <el-tooltip :content="row.order_no" placement="top">
                <span class="order-no">{{ row.order_no }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column prop="user_id" label="用户ID" width="100"></el-table-column>
          <el-table-column label="商品信息" min-width="200">
            <template #default="{ row }">
              <el-tooltip :content="row.items.map(i => i.product_title || '商品').join('、')" placement="top">
                <span class="product-multi">{{ row.items.map(i => i.product_title || '商品').join('、') }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="商家小计" width="120">
            <template #default="{ row }">
              <span class="amount">¥{{ formatAmount(row.store_subtotal) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="order_status" label="订单状态" width="120">
            <template #default="{ row }">
              <el-tag :type="getOrderStatusType(row.order_status)" size="small">
                {{ getOrderStatusName(row.order_status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="发货状态" width="120">
            <template #default="{ row }">
              <el-tag :type="getShippingStatusType(row)" size="small">
                {{ getShippingStatusName(row) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="退款状态" width="100">
            <template #default="{ row }">
              <el-tag v-if="row.has_refund" type="warning" size="small">有退款</el-tag>
              <span v-else class="text-muted">正常</span>
            </template>
          </el-table-column>
          <el-table-column prop="created_at" label="下单时间" width="160">
            <template #default="{ row }">
              {{ formatDateTime(row.created_at) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button
                type="primary"
                size="small"
                @click="viewDetail(row)"
              >
                查看详情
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
          @size-change="loadOrders"
          @current-change="loadOrders"
        >
        </el-pagination>
      </div>
    </el-card>

    <!-- 订单详情对话框 -->
    <el-dialog
      v-model="detailDialogVisible"
      title="订单详情"
      width="900px"
      :close-on-click-modal="false"
    >
      <div class="order-detail" v-if="currentOrder">
        <!-- 订单基本信息 -->
        <el-descriptions :column="3" border class="order-info">
          <el-descriptions-item label="订单ID">{{ currentOrder.order_id }}</el-descriptions-item>
          <el-descriptions-item label="订单号">
            <el-tooltip :content="currentOrder.order_no" placement="top">
              <span class="order-no">{{ currentOrder.order_no }}</span>
            </el-tooltip>
          </el-descriptions-item>
          <el-descriptions-item label="用户ID">{{ currentOrder.user_id }}</el-descriptions-item>
          <el-descriptions-item label="订单总额">
            <span class="amount">¥{{ formatAmount(currentOrder.total_amount) }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="商家小计">
            <span class="amount highlight">¥{{ formatAmount(currentOrder.store_subtotal) }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="下单时间">
            {{ formatDateTime(currentOrder.created_at) }}
          </el-descriptions-item>
        </el-descriptions>

        <!-- 收货信息 -->
        <el-descriptions :column="2" border class="shipping-info">
          <el-descriptions-item label="收货人" :span="2">
            {{ currentOrder.shipping_recipient || '-' }}
            <span v-if="currentOrder.shipping_phone" class="phone">{{ currentOrder.shipping_phone }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="收货地址" :span="2">
            {{ currentOrder.shipping_address_text || '-' }}
          </el-descriptions-item>
        </el-descriptions>

        <!-- 商品列表 -->
        <div class="items-section">
          <div class="items-header">
            <h4>商品列表</h4>
            <div class="batch-actions" v-if="currentOrder && (getPendingShipItems(currentOrder.items).length > 0 || getDeliverableItems(currentOrder.items).length > 0)">
              <!-- 待发货批量操作 -->
              <template v-if="getPendingShipItems(currentOrder.items).length > 0">
                <el-checkbox
                  v-model="selectAllPending"
                  :indeterminate="isIndeterminate"
                  @change="handleSelectAllChange"
                >
                  全选待发货
                </el-checkbox>
                <el-button type="primary" size="small" @click="showBatchShipDialog">
                  批量发货 ({{ selectedItems.length }})
                </el-button>
              </template>
              <!-- 待送达批量操作 -->
              <template v-if="getDeliverableItems(currentOrder.items).length > 0">
                <el-checkbox
                  v-model="selectAllDelivered"
                  :indeterminate="isIndeterminateDelivered"
                  @change="handleSelectAllDeliveredChange"
                >
                  全选待送达
                </el-checkbox>
                <el-button type="success" size="small" @click="batchConfirmDelivered">
                  批量确认送达 ({{ selectedDeliveredItems.length }})
                </el-button>
              </template>
            </div>
          </div>
          <el-table
            :data="currentOrder.items"
            style="width: 100%"
            size="small"
            @selection-change="handleSelectionChange"
          >
            <el-table-column type="selection" width="50" :selectable="canShip"></el-table-column>
            <el-table-column label="商品信息" min-width="200">
              <template #default="{ row }">
                <div class="product-cell">
                  <span class="product-title">{{ row.product_title || '商品' }}</span>
                  <span class="product-sku" v-if="row.sku_attrs">{{ row.sku_attrs }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="quantity" label="数量" width="80"></el-table-column>
            <el-table-column label="单价" width="100">
              <template #default="{ row }">
                ¥{{ formatAmount(row.unit_price) }}
              </template>
            </el-table-column>
            <el-table-column label="小计" width="100">
              <template #default="{ row }">
                <span class="amount">¥{{ formatAmount(row.total_price) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="发货状态" width="100">
              <template #default="{ row }">
                <el-tag :type="getItemShippingStatusType(row.shipping_status)" size="small">
                  {{ getShippingStatusDisplayName(row.shipping_status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="物流信息" width="180">
              <template #default="{ row }">
                <div v-if="row.tracking_company && row.tracking_number" class="tracking-info">
                  <span>{{ row.tracking_company }}</span>
                  <br/>
                  <el-tooltip :content="row.tracking_number" placement="top">
                    <span class="tracking-no">{{ row.tracking_number }}</span>
                  </el-tooltip>
                </div>
                <span v-else class="text-muted">-</span>
              </template>
            </el-table-column>
            <el-table-column label="发货时间" width="160">
              <template #default="{ row }">
                {{ row.shipped_at ? formatDateTime(row.shipped_at) : '-' }}
              </template>
            </el-table-column>
            <el-table-column label="退款状态" width="100">
              <template #default="{ row }">
                <el-tag v-if="row.refund_status && row.refund_status !== 'NONE'" type="warning" size="small">
                  {{ getRefundStatusName(row.refund_status) }}
                </el-tag>
                <span v-else class="text-muted">正常</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="120" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-if="canShip(row, currentOrder)"
                  type="primary"
                  size="small"
                  @click="showShipDialog(row)"
                >
                  发货
                </el-button>
                <el-button
                  v-else-if="row.shipping_status === 'SHIPPED'"
                  type="success"
                  size="small"
                  @click="confirmDelivered(row)"
                  :loading="deliveringItemIds.has(row.item_id)"
                >
                  确认送达
                </el-button>
                <span v-else-if="row.shipping_status === 'DELIVERED'" class="text-success">
                  已送达
                </span>
                <span v-else-if="row.refund_status && row.refund_status !== 'NONE' && row.refund_status !== 'REFUNDED'" class="text-warning">
                  退款中
                </span>
                <span v-else class="text-muted">-</span>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </el-dialog>

    <!-- 发货对话框 -->
    <el-dialog
      v-model="shipDialogVisible"
      title="发货"
      width="450px"
      :close-on-click-modal="false"
    >
      <el-form v-if="currentItem" :model="shipForm" label-width="100px">
        <el-form-item label="商品">
          <div class="ship-product-info">
            <span class="product-title">{{ currentItem.product_title }}</span>
            <span v-if="currentItem.sku_attrs" class="product-sku">{{ currentItem.sku_attrs }}</span>
            <span class="product-qty">x{{ currentItem.quantity }}</span>
          </div>
        </el-form-item>
        <el-form-item label="物流公司" required>
          <el-select v-model="shipForm.trackingCompany" placeholder="请选择物流公司" style="width: 100%;">
            <el-option
              v-for="company in trackingCompanies"
              :key="company"
              :label="company"
              :value="company"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="物流单号" required>
          <el-input
            v-model="shipForm.trackingNumber"
            placeholder="请输入物流单号"
            maxlength="50"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="发货备注">
          <el-input
            v-model="shipForm.remark"
            type="textarea"
            :rows="3"
            placeholder="选填"
            maxlength="200"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="shipDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitShip" :loading="shipping">
          确认发货
        </el-button>
      </template>
    </el-dialog>

    <!-- 批量发货对话框 -->
    <el-dialog
      v-model="batchShipDialogVisible"
      title="批量发货"
      width="600px"
      :close-on-click-modal="false"
    >
      <div class="batch-ship-info">
        <p>已选择 <span class="highlight">{{ selectedItems.length }}</span> 个商品进行批量发货</p>
      </div>

      <el-form :model="batchShipForm" label-width="100px">
        <el-form-item label="物流公司" required>
          <el-select v-model="batchShipForm.trackingCompany" placeholder="请选择物流公司" style="width: 100%;" clearable>
            <el-option
              v-for="company in trackingCompanies"
              :key="company"
              :label="company"
              :value="company"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="物流单号" required>
          <el-input
            v-model="batchShipForm.trackingNumber"
            placeholder="请输入物流单号"
            maxlength="50"
            clearable
          />
        </el-form-item>
        <el-form-item label="发货备注">
          <el-input
            v-model="batchShipForm.remark"
            type="textarea"
            :rows="2"
            placeholder="选填"
            maxlength="200"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="batchShipDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitBatchShip" :loading="batchShipping" :disabled="selectedItems.length === 0">
          确认批量发货
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script>
import axios from 'axios';

export default {
  name: 'OrderList',
  data() {
    return {
      loading: false,
      orders: [],
      currentOrder: null,
      currentItem: null,
      currentPage: 1,
      pageSize: 10,
      total: 0,
      filterStatus: '',
      dateRange: null,
      detailDialogVisible: false,
      shipDialogVisible: false,
      shipping: false,
      trackingCompanies: [],
      stats: {
        orderCount: 0,
        itemCount: 0,
        totalAmount: '0.00',
        pendingShipCount: 0
      },
      shipForm: {
        trackingCompany: '',
        trackingNumber: '',
        remark: ''
      },
      // 批量发货相关
      batchShipDialogVisible: false,
      batchShipping: false,
      selectedItems: [],
      selectAllPending: false,
      isIndeterminate: false,
      // 批量确认送达相关
      deliveringItemIds: new Set(),
      selectedDeliveredItems: [],
      selectAllDelivered: false,
      isIndeterminateDelivered: false,
      batchShippingDelivered: false,
      batchShipForm: {
        trackingCompany: '',
        trackingNumber: '',
        remark: ''
      }
    };
  },
  computed: {
    // 获取当前订单中所有待发货的商品
    pendingShipItems() {
      if (!this.currentOrder) return [];
      return this.getPendingShipItems(this.currentOrder.items);
    }
  },
  mounted() {
    // 立即加载订单列表（用户最关心）
    this.loadOrders()

    // 延迟加载统计信息
    if ('requestIdleCallback' in window) {
      requestIdleCallback(() => {
        this.loadStats()
      }, { timeout: 500 })
    } else {
      setTimeout(() => {
        this.loadStats()
      }, 200)
    }

    // 延迟加载物流公司列表（点击发货按钮时才需要）
    if ('requestIdleCallback' in window) {
      requestIdleCallback(() => {
        this.loadTrackingCompanies()
      }, { timeout: 1500 })
    } else {
      setTimeout(() => {
        this.loadTrackingCompanies()
      }, 500)
    }
  },
  methods: {
    async loadOrders() {
      this.loading = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const params = {
          page: this.currentPage - 1,
          size: this.pageSize
        };

        if (this.filterStatus) {
          params.status = this.filterStatus;
        }

        if (this.dateRange && this.dateRange.length === 2) {
          params.startDate = this.dateRange[0];
          params.endDate = this.dateRange[1];
        }

        const response = await axios.get(`/api/orders`, {
          headers: { Authorization: `Bearer ${token}` },
          params
        });

        if (response.data && response.data.orders) {
          this.orders = response.data.orders;
          this.total = response.data.total;
        }
      } catch (error) {
        console.error('加载订单列表失败:', error);
        this.$message.error('加载订单列表失败');
      } finally {
        this.loading = false;
      }
    },

    async loadStats() {
      try {
        const token = localStorage.getItem('merchant_token');
        const params = {};

        if (this.dateRange && this.dateRange.length === 2) {
          params.startDate = this.dateRange[0];
          params.endDate = this.dateRange[1];
        }

        const response = await axios.get(`/api/orders/stats`, {
          headers: { Authorization: `Bearer ${token}` },
          params
        });

        if (response.data) {
          this.stats = response.data;
        }
      } catch (error) {
        console.error('加载统计信息失败:', error);
      }
    },

    async loadTrackingCompanies() {
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.get(`/api/orders/tracking-companies`, {
          headers: { Authorization: `Bearer ${token}` }
        });

        if (response.data && response.data.companies) {
          this.trackingCompanies = response.data.companies;
        }
      } catch (error) {
        console.error('加载物流公司列表失败:', error);
        // 默认物流公司列表
        this.trackingCompanies = [
          '顺丰速运', '中国邮政', '圆通快递', '中通快递',
          '申通快递', '韵达速递', '京东物流', '菜鸟裹裹', '德邦物流', '其他'
        ];
      }
    },

    async viewDetail(order) {
      // 先保存订单ID，然后从后端获取完整数据
      const orderId = order.order_id;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.get(`/api/orders/${orderId}`, {
          headers: { Authorization: `Bearer ${token}` }
        });
        if (response.data) {
          this.currentOrder = JSON.parse(JSON.stringify(response.data));
          this.detailDialogVisible = true;
        }
      } catch (error) {
        console.error('加载订单详情失败:', error);
        this.$message.error('加载订单详情失败');
      }
    },

    async refreshDetail() {
      if (!this.currentOrder || !this.currentOrder.order_id) return;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.get(`/api/orders/${this.currentOrder.order_id}`, {
          headers: { Authorization: `Bearer ${token}` }
        });
        if (response.data) {
          // 深拷贝新数据，确保Vue响应式系统能检测到变化
          const newOrderData = JSON.parse(JSON.stringify(response.data));

          // 更新当前订单数据（强制触发响应式更新）
          this.currentOrder = newOrderData;

          // 更新列表中对应的订单数据
          const index = this.orders.findIndex(o => o.order_id === this.currentOrder.order_id);
          if (index !== -1) {
            // 深拷贝更新列表中的数据
            this.orders[index] = JSON.parse(JSON.stringify(newOrderData));
          }
        }
      } catch (error) {
        console.error('刷新订单详情失败:', error);
      }
    },

    // 直接在单个订单对象中更新指定商品项的字段
    updateItemInOrder(order, itemId, updateData) {
      if (!order || !order.items) return;
      const item = order.items.find(i => i.item_id === itemId);
      if (item) {
        Object.assign(item, updateData);
      }
    },

    // 在订单列表 orders 中找到并更新所有匹配的订单项
    updateItemInOrders(itemId, updateData) {
      for (const order of this.orders) {
        if (!order.items) continue;
        const item = order.items.find(i => i.item_id === itemId);
        if (item) {
          Object.assign(item, updateData);
        }
      }
    },

    canShip(item, order) {
      // 必须传入订单信息
      if (!order) {
        return false;
      }
      // 订单未付款（待支付）不能发货
      // 详情接口返回的字段名是 status，列表接口返回的是 order_status
      const orderStatus = order.order_status || order.status;
      if (orderStatus === 'PENDING') {
        return false;
      }
      // 待发货状态 且 没有退款申请中的状态
      if (item.shipping_status !== 'PENDING') {
        return false;
      }
      // 检查退款状态：
      // - NONE: 无退款，可以发货
      // - REJECTED: 退款被拒绝，可以发货
      // - REQUESTED: 退款申请中，不可以发货
      // - APPROVED: 已同意退款，不可以发货（已退款）
      // - REFUNDED: 已退款，不可以发货
      if (item.refund_status && item.refund_status !== 'NONE' && item.refund_status !== 'REJECTED') {
        return false;
      }
      return true;
    },

    showShipDialog(item) {
      this.currentItem = item;
      this.shipForm = {
        trackingCompany: '',
        trackingNumber: '',
        remark: ''
      };
      this.shipDialogVisible = true;
    },

    async submitShip() {
      if (!this.shipForm.trackingCompany) {
        this.$message.warning('请选择物流公司');
        return;
      }
      if (!this.shipForm.trackingNumber.trim()) {
        this.$message.warning('请输入物流单号');
        return;
      }

      this.shipping = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.post(
          `/api/orders/${this.currentItem.item_id}/ship`,
          {
            trackingCompany: this.shipForm.trackingCompany,
            trackingNumber: this.shipForm.trackingNumber,
            remark: this.shipForm.remark
          },
          { headers: { Authorization: `Bearer ${token}` } }
        );

        if (response.data && response.data.success) {
          this.$message.success('发货成功');
          this.shipDialogVisible = false;

          const now = response.data.shippedAt || new Date().toISOString().replace('T', ' ').substring(0, 19);
          const updateData = {
            shipping_status: 'SHIPPED',
            tracking_company: this.shipForm.trackingCompany,
            tracking_number: this.shipForm.trackingNumber,
            shipped_at: now
          };

          // 直接更新详情弹窗中的商品数据
          if (this.detailDialogVisible && this.currentOrder) {
            this.updateItemInOrder(this.currentOrder, this.currentItem.item_id, updateData);
          }
          // 直接更新列表中的订单数据
          this.updateItemInOrders(this.currentItem.item_id, updateData);
          // 更新 currentItem 引用
          if (this.currentItem) {
            Object.assign(this.currentItem, updateData);
          }

          // 后台静默刷新
          this.loadOrders();
          this.loadStats();
        } else {
          this.$message.error(response.data?.error || '发货失败');
        }
      } catch (error) {
        console.error('发货失败:', error);
        this.$message.error(error.response?.data?.error || '发货失败');
      } finally {
        this.shipping = false;
      }
    },

    // 获取待发货的商品列表
    getPendingShipItems(items) {
      if (!items || !this.currentOrder) return [];
      return items.filter(item => this.canShip(item, this.currentOrder));
    },

    // 全选待发货商品
    handleSelectAllChange(val) {
      if (!this.currentOrder) {
        this.selectedItems = [];
        return;
      }
      const pendingItems = this.getPendingShipItems(this.currentOrder.items);
      this.selectedItems = val ? [...pendingItems] : [];
      this.isIndeterminate = false;
    },

    // 选择项变化
    handleSelectionChange(selection) {
      const pendingItems = this.getPendingShipItems(this.currentOrder?.items || []);
      this.selectedItems = selection.filter(item => this.canShip(item));
      this.selectAllPending = selection.length === pendingItems.length && pendingItems.length > 0;
      this.isIndeterminate = this.selectedItems.length > 0 && this.selectedItems.length < pendingItems.length;
    },

    // 显示批量发货对话框
    showBatchShipDialog() {
      this.batchShipDialogVisible = true;
    },

    // 确认送达
    async confirmDelivered(item) {
      if (!item || !item.item_id) return;
      this.deliveringItemIds.add(item.item_id);
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.post(
          `/api/orders/items/${item.item_id}/confirm-delivered`,
          {},
          { headers: { Authorization: `Bearer ${token}` } }
        );
        if (response.data && response.data.success) {
          this.$message.success('确认送达成功');

          const now = response.data.deliveredAt || new Date().toISOString().replace('T', ' ').substring(0, 19);
          const updateData = {
            shipping_status: 'DELIVERED',
            delivered_at: now
          };

          // 直接更新详情弹窗和列表中的数据
          if (this.detailDialogVisible && this.currentOrder) {
            this.updateItemInOrder(this.currentOrder, item.item_id, updateData);
          }
          this.updateItemInOrders(item.item_id, updateData);

          // 后台静默刷新
          this.loadOrders();
          this.loadStats();
        } else {
          this.$message.error(response.data?.error || '确认送达失败');
        }
      } catch (error) {
        console.error('确认送达失败:', error);
        this.$message.error(error.response?.data?.error || '确认送达失败');
      } finally {
        this.deliveringItemIds.delete(item.item_id);
      }
    },

    // 提交批量发货
    async submitBatchShip() {
      // 验证统一物流信息
      if (!this.batchShipForm.trackingCompany) {
        this.$message.warning('请选择物流公司');
        return;
      }
      if (!this.batchShipForm.trackingNumber) {
        this.$message.warning('请填写物流单号');
        return;
      }

      this.batchShipping = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.post(
          '/api/orders/batch-ship',
          {
            itemIds: this.selectedItems.map(item => item.item_id),
            trackingCompany: this.batchShipForm.trackingCompany,
            trackingNumber: this.batchShipForm.trackingNumber,
            remark: this.batchShipForm.remark
          },
          { headers: { Authorization: `Bearer ${token}` } }
        );

        if (response.data && response.data.success) {
          const { successCount, failedCount } = response.data;
          this.$message.success(`批量发货完成：成功 ${successCount} 件，失败 ${failedCount} 件`);
          this.batchShipDialogVisible = false;

          const now = new Date().toISOString().replace('T', ' ').substring(0, 19);
          const updateData = {
            shipping_status: 'SHIPPED',
            tracking_company: this.batchShipForm.trackingCompany,
            tracking_number: this.batchShipForm.trackingNumber,
            shipped_at: now
          };

          // 直接更新详情弹窗和列表中的数据
          if (this.detailDialogVisible && this.currentOrder) {
            this.selectedItems.forEach(item => {
              this.updateItemInOrder(this.currentOrder, item.item_id, updateData);
            });
          }
          this.selectedItems.forEach(item => {
            this.updateItemInOrders(item.item_id, updateData);
          });

          // 重置选择
          this.selectedItems = [];
          this.selectAllPending = false;
          this.isIndeterminate = false;

          // 后台静默刷新
          this.loadOrders();
          this.loadStats();
        } else {
          this.$message.error(response.data?.error || '批量发货失败');
        }
      } catch (error) {
        console.error('批量发货失败:', error);
        this.$message.error(error.response?.data?.error || '批量发货失败');
      } finally {
        this.batchShipping = false;
      }
    },

    // 获取待送达的商品列表（已发货状态的商品）
    getDeliverableItems(items) {
      if (!items) return [];
      return items.filter(item => item.shipping_status === 'SHIPPED');
    },

    // 全选待送达商品
    handleSelectAllDeliveredChange(val) {
      if (!this.currentOrder) {
        this.selectedDeliveredItems = [];
        return;
      }
      const deliverableItems = this.getDeliverableItems(this.currentOrder.items);
      this.selectedDeliveredItems = val ? [...deliverableItems] : [];
      this.isIndeterminateDelivered = false;
    },

    // 选择项变化（待送达）
    handleDeliveredSelectionChange(selection) {
      const deliverableItems = this.getDeliverableItems(this.currentOrder?.items || []);
      this.selectedDeliveredItems = selection.filter(item => item.shipping_status === 'SHIPPED');
      this.selectAllDelivered = selection.length === deliverableItems.length && deliverableItems.length > 0;
      this.isIndeterminateDelivered = this.selectedDeliveredItems.length > 0 && this.selectedDeliveredItems.length < deliverableItems.length;
    },

    // 批量确认送达
    async batchConfirmDelivered() {
      if (!this.selectedDeliveredItems || this.selectedDeliveredItems.length === 0) {
        this.$message.warning('请选择要确认送达的商品');
        return;
      }

      this.batchShippingDelivered = true;
      try {
        const token = localStorage.getItem('merchant_token');
        const response = await axios.post(
          '/api/orders/batch-confirm-delivered',
          {
            itemIds: this.selectedDeliveredItems.map(item => item.item_id)
          },
          { headers: { Authorization: `Bearer ${token}` } }
        );

        if (response.data && response.data.success) {
          const { successCount, failedCount } = response.data;
          this.$message.success(`批量确认送达完成：成功 ${successCount} 件，失败 ${failedCount} 件`);

          const now = new Date().toISOString().replace('T', ' ').substring(0, 19);
          const updateData = {
            shipping_status: 'DELIVERED',
            delivered_at: now
          };

          // 直接更新详情弹窗和列表中的数据
          if (this.detailDialogVisible && this.currentOrder) {
            this.selectedDeliveredItems.forEach(item => {
              this.updateItemInOrder(this.currentOrder, item.item_id, updateData);
            });
          }
          this.selectedDeliveredItems.forEach(item => {
            this.updateItemInOrders(item.item_id, updateData);
          });

          // 重置选择
          this.selectedDeliveredItems = [];
          this.selectAllDelivered = false;
          this.isIndeterminateDelivered = false;

          // 后台静默刷新
          this.loadOrders();
          this.loadStats();
        } else {
          this.$message.error(response.data?.error || '批量确认送达失败');
        }
      } catch (error) {
        console.error('批量确认送达失败:', error);
        this.$message.error(error.response?.data?.error || '批量确认送达失败');
      } finally {
        this.batchShippingDelivered = false;
      }
    },

    formatAmount(amount) {
      if (!amount) return '0.00';
      const num = typeof amount === 'string' ? parseFloat(amount) : amount;
      return num.toFixed(2);
    },

    formatDateTime(dateTime) {
      if (!dateTime) return '-';
      try {
        return new Date(dateTime).toLocaleString('zh-CN', { hour12: false });
      } catch (e) {
        return dateTime;
      }
    },

    formatDate(date) {
      if (!date) return '-';
      try {
        return new Date(date).toLocaleDateString('zh-CN');
      } catch (e) {
        return date;
      }
    },

    getOrderStatusType(status) {
      const statusMap = {
        'PENDING': 'info',
        'PENDING_SHIPPED': 'warning',
        'SHIPPED': 'primary',
        'DELIVERED': 'success',
        'COMPLETED': 'success',
        'CANCELLED': 'info',
        'REFUNDED': 'info',
        'EXPIRED': 'info',
        'REFUND_PENDING': 'warning',
        'REFUND_REJECTED': 'danger',
        'PARTIAL_REFUND_COMPLETED': 'primary'
      };
      return statusMap[status] || 'info';
    },

    getOrderStatusName(status) {
      const statusMap = {
        'PENDING': '待支付',
        'PENDING_SHIPPED': '待发货',
        'SHIPPED': '已发货',
        'DELIVERED': '已送达',
        'COMPLETED': '已完成',
        'CANCELLED': '已取消',
        'REFUNDED': '已退款',
        'EXPIRED': '已过期',
        'REFUND_PENDING': '退款中',
        'REFUND_REJECTED': '拒绝退款',
        'PARTIAL_REFUND_COMPLETED': '部分退款完成'
      };
      return statusMap[status] || status;
    },

    getShippingStatusType(order) {
      // 根据订单中商品的发货状态判断
      const hasShipped = order.items.some(item => item.shipping_status === 'SHIPPED');
      const hasDelivered = order.items.some(item => item.shipping_status === 'DELIVERED');
      // 待发货：状态为PENDING，且退款状态为NONE或REJECTED（无退款或退款被拒绝）
      const hasPending = order.items.some(item =>
        item.shipping_status === 'PENDING' &&
        (!item.refund_status || item.refund_status === 'NONE' || item.refund_status === 'REJECTED')
      );

      if (hasDelivered) return 'success';
      if (hasShipped) return 'primary';
      if (hasPending) return 'warning';
      return 'info';
    },

    getShippingStatusName(order) {
      const hasDelivered = order.items.some(item => item.shipping_status === 'DELIVERED');
      const hasShipped = order.items.some(item => item.shipping_status === 'SHIPPED');
      // 待发货：状态为PENDING，且退款状态为NONE或REJECTED（无退款或退款被拒绝）
      const hasPending = order.items.some(item =>
        item.shipping_status === 'PENDING' &&
        (!item.refund_status || item.refund_status === 'NONE' || item.refund_status === 'REJECTED')
      );

      if (hasDelivered) return '已送达';
      if (hasShipped) return '已发货';
      if (hasPending) return '待发货';
      return '已发货';
    },

    getItemShippingStatusType(status) {
      const statusMap = {
        'PENDING': 'warning',
        'PREPARING': 'info',
        'SHIPPED': 'primary',
        'DELIVERED': 'success',
        'RECEIVED': 'success'
      };
      return statusMap[status] || 'info';
    },

    getShippingStatusDisplayName(status) {
      const statusMap = {
        'PENDING': '待发货',
        'PREPARING': '准备中',
        'SHIPPED': '已发货',
        'DELIVERED': '已送达',
        'RECEIVED': '已收货'
      };
      return statusMap[status] || status;
    },

    getRefundStatusName(status) {
      const statusMap = {
        'NONE': '正常',
        'REQUESTED': '退款申请中',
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
.order-list {
  padding: 0;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 0;
  font-size: 20px;
  color: #303133;
}

.header-actions {
  display: flex;
  gap: 12px;
  align-items: center;
}

.status-select {
  width: 140px;
}

.date-picker {
  width: 280px;
}

/* 统计卡片 */
.stats-cards {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}

.stats-card {
  text-align: center;
}

.stats-card.warning {
  border-left: 4px solid #e6a23c;
}

.stats-content {
  padding: 8px 0;
}

.stats-label {
  font-size: 14px;
  color: #909399;
  margin-bottom: 8px;
}

.stats-value {
  font-size: 24px;
  font-weight: bold;
  color: #303133;
}

.stats-value.amount {
  color: #f56c6c;
}

/* 表格样式 */
.table-container {
  margin-bottom: 20px;
}

.order-no {
  font-family: monospace;
  font-size: 12px;
  color: #409eff;
}

.product-info {
  margin-bottom: 4px;
}

.product-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.product-title {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-single {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  line-height: 1;
  color: #303133;
  cursor: default;
}

.product-multi {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  line-height: 1;
  color: #303133;
}

.product-qty {
  color: #909399;
  margin-left: 8px;
}

.product-sku {
  font-size: 12px;
  color: #909399;
}

.more-items {
  font-size: 12px;
  color: #909399;
}

.amount {
  color: #f56c6c;
  font-weight: 500;
}

.amount.highlight {
  font-size: 16px;
  font-weight: bold;
}

/* 详情弹窗 */
.order-detail {
  padding: 0;
}

.order-info {
  margin-bottom: 16px;
}

.shipping-info {
  margin-bottom: 16px;
}

.phone {
  margin-left: 12px;
  color: #909399;
}

.items-section {
  margin-top: 16px;
}

.items-section h4 {
  margin: 0 0 12px 0;
  font-size: 16px;
  color: #303133;
}

.product-cell {
  display: flex;
  flex-direction: column;
}

.tracking-info {
  font-size: 12px;
}

.tracking-no {
  font-family: monospace;
  color: #409eff;
}

/* 发货弹窗 */
.ship-product-info {
  background: #f5f7fa;
  padding: 8px 12px;
  border-radius: 4px;
}

.ship-product-info .product-title {
  display: block;
  font-weight: 500;
}

.ship-product-info .product-sku {
  display: block;
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
}

.ship-product-info .product-qty {
  display: block;
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
}

/* 分页 */
.pagination-container {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

/* 文本颜色 */
.text-muted {
  color: #c0c4cc;
}

.text-warning {
  color: #e6a23c;
}

.text-info {
  color: #909399;
}

.text-success {
  color: #67c23a;
}

.text-danger {
  color: #f56c6c;
}

/* 响应式 */
@media (max-width: 1200px) {
  .stats-cards {
    grid-template-columns: repeat(2, 1fr);
  }
}

/* 批量发货相关样式 */
.items-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.items-header h4 {
  margin: 0;
  font-size: 16px;
  color: #303133;
}

.batch-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.batch-ship-info {
  background: #f5f7fa;
  padding: 12px 16px;
  border-radius: 4px;
  margin-bottom: 16px;
}

.batch-ship-info p {
  margin: 0 0 8px 0;
}

.batch-ship-info p:last-child {
  margin-bottom: 0;
}

.batch-ship-info .highlight {
  color: #409eff;
  font-weight: bold;
}

.batch-ship-info .tip {
  font-size: 12px;
  color: #909399;
}
</style>
