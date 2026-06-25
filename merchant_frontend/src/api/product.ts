import api from './auth';

export interface Product {
  id: number;
  title: string;
  subtitle?: string;
  category_id?: number;
  category_name?: string;
  minPrice: number;
  isActive?: number;
  images: Array<{
    url: string;
    sortOrder: number;
  }>;
  skuCount: number;
  createdAt: string;
}

export interface ProductDetail extends Omit<Product, 'minPrice' | 'skuCount'> {
  description?: string;
  brand?: string;
  basePrice: number;
  category_id?: number;
  category_type?: string;
  skuCount: number;
  skus: Array<{
    id: number;
    skuCode?: string;
    attrs?: string;
    price: number;
    marketPrice?: number;
  }>;
  images: Array<{
    id: number;
    url: string;
    sortOrder: number;
  }>;
}

export interface ProductListResponse {
  products: Product[];
  total: number;
  page: number;
  size: number;
}

export const productApi = {
  getProducts: async (params?: {
    page?: number;
    size?: number;
    category_id?: number;
    keyword?: string;
    is_active?: number;
  }): Promise<ProductListResponse> => {
    const response = await api.get('/api/products', { params });
    return response.data;
  },

  getProduct: async (id: number): Promise<ProductDetail> => {
    const response = await api.get(`/api/products/${id}`);
    return response.data;
  },

  createProduct: async (data: {
    title: string;
    subtitle?: string;
    description?: string;
    category_id?: number;
    brand?: string;
    basePrice: number;
  }): Promise<{ id: number; message: string }> => {
    const response = await api.post('/api/products', data);
    return response.data;
  },

  updateProduct: async (id: number, data: Partial<{
    title: string;
    subtitle?: string;
    description?: string;
    category_id?: number;
    brand?: string;
    basePrice: number;
  }>): Promise<{ message: string }> => {
    const response = await api.put(`/api/products/${id}`, data);
    return response.data;
  },

  deleteProduct: async (id: number): Promise<{ message: string }> => {
    const response = await api.delete(`/api/products/${id}`);
    return response.data;
  },
 
  // 逻辑删除（永久从列表隐藏）
  deleteProductHard: async (id: number): Promise<{ message: string }> => {
    const response = await api.delete(`/api/products/${id}/delete`);
    return response.data;
  },
 
  // 上架商品
  publishProduct: async (id: number): Promise<{ message: string }> => {
    const response = await api.post(`/api/products/${id}/publish`);
    return response.data;
  },

  // SKU 管理接口
  getProductSkus: async (productId: number): Promise<{ skus: ProductSku[] }> => {
    const response = await api.get(`/api/products/${productId}/skus`);
    return response.data;
  },

  addProductSku: async (productId: number, data: {
    attrs?: string;
    price: number;
    marketPrice?: number;
  }): Promise<{ id: number; message: string }> => {
    const response = await api.post(`/api/products/${productId}/skus`, data);
    return response.data;
  },

  updateProductSku: async (productId: number, skuId: number, data: Partial<{
    attrs?: string;
    price?: number;
    marketPrice?: number;
  }>): Promise<{ message: string }> => {
    const response = await api.put(`/api/products/${productId}/skus/${skuId}`, data);
    return response.data;
  },

  deleteProductSku: async (productId: number, skuId: number): Promise<{ message: string }> => {
    const response = await api.delete(`/api/products/${productId}/skus/${skuId}`);
    return response.data;
  },

  // 商品图片管理接口
  uploadProductImage: async (productId: number, file: File, sortOrder?: number): Promise<{ message: string; image: { id: number; url: string; sortOrder: number } }> => {
    const formData = new FormData();
    formData.append('image', file);
    if (sortOrder !== undefined) {
      formData.append('sortOrder', sortOrder.toString());
    }

    const response = await api.post(`/api/products/${productId}/upload-image`, formData, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
    });
    return response.data;
  },

  deleteProductImage: async (productId: number, imageId: number): Promise<{ message: string }> => {
    const response = await api.delete(`/api/products/${productId}/images/${imageId}`);
    return response.data;
  },

  updateImageSort: async (productId: number, imageId: number, sortOrder: number): Promise<{ message: string }> => {
    const response = await api.put(`/api/products/${productId}/images/${imageId}/sort`, { sortOrder });
    return response.data;
  },
};

// SKU 接口类型定义
export interface ProductSku {
  id: number;
  skuCode?: string;
  attrs?: string;
  price: number;
  marketPrice?: number;
  createdAt: string;
}