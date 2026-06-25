import axios from 'axios';

// 使用相对路径，通过Vite代理转发到后端
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '';

// 创建axios实例
const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 8000, // 优化：减少超时时间到8秒，快速失败
});

// 请求计数器（用于全局loading状态）
let requestCount = 0;

// 请求拦截器：自动添加token
api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('merchant_token');
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    
    // 增加请求计数
    requestCount++;
    
    // 可以在这里触发全局loading状态（如果需要）
    // document.body.classList.add('global-loading');
    
    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

// 响应拦截器：处理token过期和请求计数
api.interceptors.response.use(
  (response) => {
    // 减少请求计数
    requestCount = Math.max(0, requestCount - 1);
    
    // 如果没有更多请求，可以隐藏全局loading
    // if (requestCount === 0) {
    //   document.body.classList.remove('global-loading');
    // }
    
    return response;
  },
  (error) => {
    // 请求失败也要减少计数
    requestCount = Math.max(0, requestCount - 1);

    const status = error.response?.status;
    const errorMsg = error.response?.data?.error;

    if (status === 401) {
      // 只在非登录页面上处理token过期重定向
      if (window.location.pathname !== '/login') {
        localStorage.removeItem('merchant_token');
        localStorage.removeItem('merchant_store');
        window.location.href = '/login';
      }
    } else if (status === 403 && window.location.pathname !== '/login') {
      // 商家账号被封禁/关闭，跳转到登录页并显示提示
      localStorage.removeItem('merchant_token');
      localStorage.removeItem('merchant_store');

      let message = errorMsg || '商家账号状态异常';
      if (errorMsg?.includes('已被暂停')) {
        message = '您的商家账号已被暂停，如有疑问请联系客服';
      } else if (errorMsg?.includes('已被关闭')) {
        message = '您的商家账号已被关闭';
      }

      // 使用自定义事件传递封禁消息给Layout组件
      window.dispatchEvent(new CustomEvent('merchant:banned', { detail: { message } }));

      window.location.href = '/login?banned=1';
    }
    return Promise.reject(error);
  }
);

// 获取当前活跃请求数量（可用于全局loading状态）
export const getActiveRequestCount = () => requestCount;

export interface LoginRequest {
  username: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  store: {
    id: number;
    name: string;
    status: string;
  };
}

export interface StoreInfo {
  id: number;
  name: string;
  status: string;
  createdAt: string;
  logoUrl?: string;
  bannerUrl?: string;
  licenseUrl?: string;
  contactPhone?: string;
  contactEmail?: string;
  description?: string;
}

export interface QrCodeResponse {
  sessionId: string;
  qrContent: string;
  expiresIn: number;
}

export interface QrLoginStatus {
  status: 'waiting' | 'scanned' | 'confirmed' | 'expired';
  token?: string;
  store?: {
    id: number;
    name: string;
    status: string;
  };
}

export interface StoreStatusResponse {
  status: string;
  store: {
    id: number;
    name: string;
    status: string;
  };
}

export const authApi = {
  login: async (data: LoginRequest): Promise<LoginResponse> => {
    const response = await api.post('/api/auth/login', data);
    return response.data;
  },

  // 检查商家账号状态（用于实时检测封禁）
  checkStoreStatus: async (): Promise<StoreStatusResponse> => {
    const response = await api.get('/api/auth/check-store-status');
    return response.data;
  },

  getStoreInfo: async (): Promise<StoreInfo> => {
    const response = await api.get('/api/store');
    return response.data;
  },

  updateStoreInfo: async (data: { name: string }): Promise<{ message: string }> => {
    const response = await api.put('/api/store', data);
    return response.data;
  },

  generateQrCode: async (): Promise<QrCodeResponse> => {
    const response = await api.post('/api/auth/generate-qr');
    return response.data;
  },

  checkQrLoginStatus: async (sessionId: string): Promise<QrLoginStatus> => {
    const response = await api.get(`/api/auth/qr-login-status/${sessionId}`);
    return response.data;
  },

  // 获取dashboard统计数据
  getDashboardStats: async (): Promise<any> => {
    const response = await api.get('/api/store/dashboard/stats');
    return response.data;
  },

  // 获取销售趋势数据（用于图表）
  getSalesTrend: async (days: number = 7): Promise<any> => {
    const response = await api.get('/api/store/dashboard/sales-trend', { params: { days } });
    return response.data;
  },

  // 获取销售分类占比数据（用于饼图）
  getCategoryRatio: async (): Promise<any> => {
    const response = await api.get('/api/store/dashboard/category-ratio');
    return response.data;
  },

  // 获取热门商品销售排行（用于饼图）
  getTopProducts: async (): Promise<any> => {
    const response = await api.get('/api/store/dashboard/top-products');
    return response.data;
  },

  // 获取退款趋势统计（用于折线图）
  getRefundTrend: async (days: number = 30): Promise<any> => {
    const response = await api.get('/api/store/dashboard/refund-trend', { params: { days } });
    return response.data;
  },

  // 获取订单状态分布数据（用于饼图）
  getOrderStatus: async (): Promise<any> => {
    const response = await api.get('/api/store/dashboard/order-status');
    return response.data;
  },

  // 获取最近活动（支持加载更多分页）
  getRecentActivities: async (params?: { page?: number; size?: number }): Promise<any> => {
    const response = await api.get('/api/store/dashboard/activities', { params });
    return response.data;
  },
};

export default api;
