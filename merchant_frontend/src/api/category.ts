import api from './auth';

export interface Category {
  id: number;
  name: string;
  description: string;
  sort_order: number;
  is_active: number;
  created_at: string;
  product_count: number;
}

// 管理员分类接口
export interface AdminCategory {
  id: number;
  name: string;
  description?: string;
  parent_id?: number;
  level: number;
  sort_order: number;
  icon_url?: string;
  is_active: number;
  created_by: number;
  updated_by?: number;
  created_at: string;
  updated_at: string;
  createdByUserName?: string;
  updatedByUserName?: string;
}

// 店铺选择的管理员分类映射
export interface StoreAdminCategoryMapping {
  id: number;
  store_id: number;
  bk_category_id: number;
  custom_name?: string;
  sort_order: number;
  is_active: number;
  created_at: string;
  updated_at: string;
  // 关联的管理员分类信息
  adminCategory?: AdminCategory;
}

// 统一的分类选择项
export interface CategoryOption {
  id: number;
  name: string;
  type: 'store' | 'admin'; // 店铺分类或管理员分类
  description?: string;
  is_active: number;
  adminCategory?: AdminCategory; // 管理员分类的详细信息
  mapping?: StoreAdminCategoryMapping; // 映射信息
}

export const categoryApi = {
  // 获取店铺自己的分类
  getCategories: async (): Promise<{ categories: Category[] }> => {
    const response = await api.get('/api/categories');
    return response.data;
  },

  // 添加店铺自己的分类
  addCategory: async (name: string): Promise<{ message: string; name: string }> => {
    const response = await api.post('/api/categories', { name });
    return response.data;
  },

  // 删除店铺自己的分类
  deleteCategory: async (name: string): Promise<{ message: string }> => {
    const response = await api.delete(`/api/categories/${encodeURIComponent(name)}`);
    return response.data;
  },

  // 获取所有管理员分类
  getAdminCategories: async (): Promise<{ categories: AdminCategory[] }> => {
    const response = await api.get('/api/categories/admin-categories');
    return response.data;
  },

  // 获取店铺选择的管理员分类映射
  getStoreAdminCategoryMappings: async (): Promise<{ mappings: StoreAdminCategoryMapping[] }> => {
    const response = await api.get('/api/categories/store/admin-category-mappings');
    return response.data;
  },

  // 选择管理员分类
  selectAdminCategory: async (bkCategoryId: number, customName?: string): Promise<{ message: string }> => {
    const response = await api.post('/api/categories/store/admin-category-mappings', {
      bk_category_id: bkCategoryId,
      custom_name: customName
    });
    return response.data;
  },

  // 取消选择管理员分类
  unselectAdminCategory: async (mappingId: number): Promise<{ message: string }> => {
    const response = await api.delete(`/api/categories/store/admin-category-mappings/${mappingId}`);
    return response.data;
  },

  // 更新管理员分类映射（自定义名称、排序等）
  updateAdminCategoryMapping: async (
    mappingId: number,
    data: { custom_name?: string; sort_order?: number; is_active?: number }
  ): Promise<{ message: string }> => {
    const response = await api.put(`/api/categories/store/admin-category-mappings/${mappingId}`, data);
    return response.data;
  },

  // 获取统一的分分类选项（店铺分类 + 已选择的管理员分类）
  getUnifiedCategoryOptions: async (): Promise<{ options: CategoryOption[] }> => {
    const response = await api.get('/api/categories/unified-options');
    return response.data;
  },
};