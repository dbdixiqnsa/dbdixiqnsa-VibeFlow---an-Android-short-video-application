import api from './auth';

export interface OrderItem {
  item_id: number;
  product_id: number;
  product_title: string;
  product_image?: string;
  sku_attrs?: string;
  quantity: number;
  unit_price: number;
  total_price: number;
  shipping_status: string;
  tracking_company?: string;
  tracking_number?: string;
  shipped_at?: string;
  delivered_at?: string;
  refund_status?: string;
}

export interface Order {
  order_id: number;
  order_no: string;
  user_id: number;
  total_amount: number;
  paid_amount: number;
  order_status: string;
  shipping_recipient?: string;
  shipping_phone?: string;
  shipping_address_text?: string;
  created_at: string;
  updated_at: string;
  items: OrderItem[];
  store_subtotal: string;
  total_quantity: number;
  has_refund: boolean;
}

export interface OrderListResponse {
  orders: Order[];
  total: number;
  page: number;
  size: number;
}

export interface OrderDetail extends Order {
  status: string;
  payment_method?: string;
  shipping_postal_code?: string;
  remark?: string;
  merchants?: any[];
}

export interface OrderStats {
  orderCount: number;
  itemCount: number;
  totalAmount: number | string;
  pendingShipCount: number;
}

export interface TrackingCompany {
  companies: string[];
}

export interface ShipRequest {
  trackingCompany: string;
  trackingNumber: string;
  remark?: string;
}

export interface ShipResponse {
  success: boolean;
  message: string;
  orderNo: string;
  trackingCompany: string;
  trackingNumber: string;
  shippedAt: string;
}

// 批量发货请求
export interface BatchShipRequest {
  // 新格式：只传订单项ID列表 + 统一物流信息
  itemIds: number[];
  trackingCompany: string;
  trackingNumber: string;
  remark?: string;
}

// 批量发货响应
export interface BatchShipResponse {
  success: boolean;
  message: string;
  successCount: number;
  failedCount: number;
  successItems: Array<{
    orderItemId: number;
    orderNo: string;
    trackingCompany: string;
    trackingNumber: string;
    shippedAt: string;
  }>;
  failedItems: Array<{
    orderItemId: number;
    error: string;
  }>;
}

export const orderApi = {
  // 获取订单列表
  getOrders: async (params?: {
    status?: string;
    page?: number;
    size?: number;
    startDate?: string;
    endDate?: string;
  }): Promise<OrderListResponse> => {
    const response = await api.get('/api/orders', { params });
    return response.data;
  },

  // 获取订单详情
  getOrderDetail: async (orderId: number): Promise<OrderDetail> => {
    const response = await api.get(`/api/orders/${orderId}`);
    return response.data;
  },

  // 发货
  shipOrderItem: async (orderItemId: number, data: ShipRequest): Promise<ShipResponse> => {
    const response = await api.post(`/api/orders/${orderItemId}/ship`, data);
    return response.data;
  },

  // 批量发货
  batchShip: async (data: BatchShipRequest): Promise<BatchShipResponse> => {
    const response = await api.post('/api/orders/batch-ship', data);
    return response.data;
  },

  // 确认送达（单个商品）
  confirmDelivered: async (orderItemId: number): Promise<{ success: boolean; message: string; deliveredAt?: string }> => {
    const response = await api.post(`/api/orders/items/${orderItemId}/confirm-delivered`);
    return response.data;
  },

  // 批量确认送达
  batchConfirmDelivered: async (itemIds: number[]): Promise<{
    success: boolean;
    message: string;
    successCount: number;
    failedCount: number;
    successItems: Array<{ orderItemId: number; orderNo: string; deliveredAt: string }>;
    failedItems: Array<{ orderItemId: number; error: string }>;
  }> => {
    const response = await api.post('/api/orders/batch-confirm-delivered', { itemIds });
    return response.data;
  },

  // 获取物流公司列表
  getTrackingCompanies: async (): Promise<TrackingCompany> => {
    const response = await api.get('/api/orders/tracking-companies');
    return response.data;
  },

  // 获取订单统计
  getOrderStats: async (params?: {
    startDate?: string;
    endDate?: string;
  }): Promise<OrderStats> => {
    const response = await api.get('/api/orders/stats', { params });
    return response.data;
  },

  // 获取订单项列表
  getOrderItems: async (params?: {
    status?: string;
    page?: number;
    size?: number;
  }): Promise<{
    items: any[];
    total: number;
    page: number;
    size: number;
  }> => {
    const response = await api.get('/api/orders/items', { params });
    return response.data;
  },
};
