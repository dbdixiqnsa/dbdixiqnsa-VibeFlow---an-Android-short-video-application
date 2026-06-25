import api from './config'

// 商品图片接口
export interface ProductImage {
  id: number
  productId?: number
  url: string
  sortOrder?: number
}

// 商品接口
export interface Product {
  id: number
  storeId: number
  storeName?: string
  title: string
  subtitle?: string
  description?: string
  brand?: string
  categoryId?: number
  categoryType?: string
  basePrice: number
  sales?: number
  isActive: number
  isDeleted?: number
  createdAt: string
  updatedAt: string
  imageUrl?: string
  images?: ProductImage[]
}

// 商品列表响应接口
export interface ProductsResponse {
  data: Product[]
  total: number
  page: number
  size: number
  totalPages: number
}

// 商家下拉选项接口
export interface StoreOption {
  id: number
  name: string
}

// 获取商品列表
export const getProducts = async (params?: {
  page?: number
  size?: number
  storeId?: number
  keyword?: string
  isActive?: number
  sortBy?: string
  sortOrder?: string
}): Promise<ProductsResponse> => {
  const searchParams = new URLSearchParams()

  if (params?.page !== undefined) searchParams.append('page', params.page.toString())
  if (params?.size !== undefined) searchParams.append('size', params.size.toString())
  if (params?.storeId !== undefined) searchParams.append('storeId', params.storeId.toString())
  if (params?.keyword) searchParams.append('keyword', params.keyword)
  if (params?.isActive !== undefined) searchParams.append('isActive', params.isActive.toString())
  if (params?.sortBy) searchParams.append('sortBy', params.sortBy)
  if (params?.sortOrder) searchParams.append('sortOrder', params.sortOrder)

  const response = await api.get(`/api/admin/products?${searchParams}`)
  return response.data
}

// 获取商家下拉列表（用于筛选）
export const getStoresForSelect = async (keyword?: string): Promise<StoreOption[]> => {
  const searchParams = new URLSearchParams()
  if (keyword) searchParams.append('keyword', keyword)

  const response = await api.get(`/api/admin/products/stores?${searchParams}`)
  return response.data
}

// 获取商品详情
export const getProductDetail = async (id: number): Promise<Product> => {
  const response = await api.get(`/api/admin/products/${id}`)
  return response.data
}

// 获取商品图片列表
export const getProductImages = async (id: number): Promise<ProductImage[]> => {
  const response = await api.get(`/api/admin/products/${id}/images`)
  return response.data
}

// 更新商品状态（上架/下架）
export const updateProductStatus = async (
  id: number,
  isActive: number
): Promise<{ message: string; data: Product }> => {
  const response = await api.patch(`/api/admin/products/${id}/status`, { isActive })
  return response.data
}
