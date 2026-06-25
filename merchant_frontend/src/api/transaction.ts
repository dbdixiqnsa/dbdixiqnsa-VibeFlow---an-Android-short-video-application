import api from './auth';

export interface Transaction {
  id: number;
  order_no: string;
  total_amount: number;
  paid_amount: number;
  status: string;
  payment_method?: string;
  created_at: string;
  product_title: string;
  quantity: number;
  unit_price: number;
  total_price: number;
}

export interface TransactionListResponse {
  transactions: Transaction[];
  total: number;
  page: number;
  size: number;
}

export interface TransactionSummary {
  total_sales: number;
  order_count: number;
  avg_order_value: number;
}

export const transactionApi = {
  getTransactions: async (params?: {
    startDate?: string;
    endDate?: string;
    page?: number;
    size?: number;
  }): Promise<TransactionListResponse> => {
    const response = await api.get('/api/transactions', { params });
    return response.data;
  },

  getTransactionSummary: async (params?: {
    startDate?: string;
    endDate?: string;
  }): Promise<TransactionSummary> => {
    const response = await api.get('/api/transactions/summary', { params });
    return response.data;
  },
};