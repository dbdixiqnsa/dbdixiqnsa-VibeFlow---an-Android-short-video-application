import api from './config'

// 商家接口
export interface Store {
  id: number
  applicationId?: number
  userId: number
  name: string
  status: 'ACTIVE' | 'SUSPENDED' | 'CLOSED'
  logoUrl?: string
  bannerUrl?: string
  licenseUrl?: string
  contactPhone?: string
  contactEmail?: string
  address?: string
  description?: string
  createdAt: string
  updatedAt: string
  revenue?: number
  user?: {
    realName?: string
    idCard?: string
    fullIdCard?: string
    idCardFrontUrl?: string
    idCardBackUrl?: string
  }
}

// 商家列表响应接口
export interface StoresResponse {
  stores: Store[]
  total: number
  page: number
  size: number
  totalPages: number
}

// 商家详情接口
export interface StoreDetail extends Store {
  user?: {
    realName?: string
    idCard?: string
    fullIdCard?: string  // 完整身份证号
    idCardFrontUrl?: string
    idCardBackUrl?: string
  }
}

// 获取商家列表
export const getStores = async (params?: {
  page?: number
  size?: number
  keyword?: string
  status?: string
  sortBy?: string
  sortOrder?: string
}): Promise<StoresResponse> => {
  const searchParams = new URLSearchParams()

  if (params?.page !== undefined) searchParams.append('page', params.page.toString())
  if (params?.size !== undefined) searchParams.append('size', params.size.toString())
  if (params?.keyword) searchParams.append('keyword', params.keyword)
  if (params?.status) searchParams.append('status', params.status)
  if (params?.sortBy) searchParams.append('sortBy', params.sortBy)
  if (params?.sortOrder) searchParams.append('sortOrder', params.sortOrder)

  const response = await api.get(`/api/admin/stores?${searchParams}`)
  return response.data
}

// 获取商家详情
export const getStoreDetail = async (id: number): Promise<StoreDetail> => {
  const response = await api.get(`/api/admin/stores/${id}`)
  return response.data
}

// 更新商家状态
export const updateStoreStatus = async (
  id: number,
  status: 'ACTIVE' | 'SUSPENDED' | 'CLOSED'
): Promise<{ message: string; store: Store }> => {
  const response = await api.patch(`/api/admin/stores/${id}/status`, { status })
  return response.data
}

// 批量更新商家状态
export const batchUpdateStoreStatus = async (
  ids: number[],
  status: 'ACTIVE' | 'SUSPENDED' | 'CLOSED'
): Promise<{ message: string; updatedCount: number }> => {
  const response = await api.patch('/api/admin/stores/batch/status', { ids, status })
  return response.data
}

// 营业额统计接口
export interface RevenueStats {
  storeId: number
  storeName: string
  totalRevenue: number
  orderCount: number
  avgOrderAmount: number
  todayRevenue: number
  yesterdayRevenue: number
  weekRevenue: number
  monthRevenue: number
}

// 获取商家营业额统计
export const getStoreRevenueStats = async (
  id: number,
  startDate?: string,
  endDate?: string
): Promise<RevenueStats> => {
  const searchParams = new URLSearchParams()
  if (startDate) searchParams.append('startDate', startDate)
  if (endDate) searchParams.append('endDate', endDate)

  const response = await api.get(`/api/admin/stores/${id}/revenue-stats?${searchParams}`)
  return response.data
}