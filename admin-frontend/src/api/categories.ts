import api from './config'

// 分类接口
export interface Category {
  id: number
  name: string
  description?: string
  isActive: number
  createdBy: number
  updatedBy?: number
  createdAt: string
  updatedAt: string
  createdByUserName?: string
  updatedByUserName?: string
}

// 分类详情接口（包含统计信息）
export interface CategoryDetail extends Category {
  fullPath: string
  usageCount: number
}

// 创建分类请求接口
export interface CreateCategoryRequest {
  name: string
  description?: string
}

// 更新分类请求接口
export interface UpdateCategoryRequest {
  name?: string
  description?: string
}

// 切换状态请求接口
export interface ToggleStatusRequest {
  isActive: number
}

// 更新排序请求接口
export interface UpdateSortOrderRequest {
  categoryIds: number[]
}

/**
 * 获取所有启用的分类
 */
export const getActiveCategories = async (): Promise<Category[]> => {
  const response = await api.get('/api/admin/categories/active')
  return response.data
}

/**
 * 获取分类列表（分页）
 */
export const getCategories = async (
  page = 0,
  size = 10
): Promise<{
  categories: Category[]
  total: number
  page: number
  size: number
  totalPages: number
}> => {
  const params = new URLSearchParams()
  params.append('page', page.toString())
  params.append('size', size.toString())

  const response = await api.get(`/api/admin/categories?${params}`)
  return response.data
}

/**
 * 获取分类列表（包含使用统计）- 优化版本，一次返回所有数据
 */
export const getCategoriesWithUsage = async (
  page = 0,
  size = 1000
): Promise<{
  categories: (Category & { usageCount: number })[]
  total: number
  page: number
  size: number
  totalPages: number
}> => {
  const params = new URLSearchParams()
  params.append('page', page.toString())
  params.append('size', size.toString())

  const response = await api.get(`/api/admin/categories/with-usage?${params}`)
  return response.data
}

/**
 * 获取分类详情
 */
export const getCategory = async (id: number, signal?: AbortSignal): Promise<CategoryDetail> => {
  const response = await api.get(`/api/admin/categories/${id}`, {
    signal // 传递取消信号
  })
  return response.data
}

/**
 * 获取子分类
 */
export const getSubCategories = async (id: number): Promise<Category[]> => {
  const response = await api.get(`/api/admin/categories/${id}/subcategories`)
  return response.data
}

/**
 * 创建分类
 */
export const createCategory = async (data: CreateCategoryRequest): Promise<{ message: string; category: Category }> => {
  const response = await api.post('/api/admin/categories', data)
  return response.data
}

/**
 * 更新分类
 */
export const updateCategory = async (id: number, data: UpdateCategoryRequest): Promise<{ message: string; category: Category }> => {
  const response = await api.put(`/api/admin/categories/${id}`, data)
  return response.data
}

/**
 * 删除分类
 */
export const deleteCategory = async (id: number): Promise<{ message: string }> => {
  const response = await api.delete(`/api/admin/categories/${id}`)
  return response.data
}

/**
 * 启用/禁用分类
 */
export const toggleCategoryStatus = async (id: number, isActive: number): Promise<{ message: string; category: Category }> => {
  const response = await api.patch(`/api/admin/categories/${id}/status`, { isActive })
  return response.data
}

/**
 * 批量更新排序
 */
export const updateCategoriesSortOrder = async (categoryIds: number[]): Promise<{ message: string }> => {
  const response = await api.patch('/api/admin/categories/sort', { categoryIds })
  return response.data
}