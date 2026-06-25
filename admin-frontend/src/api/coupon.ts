import api from './config'

// 优惠券类型
export type CouponType = 'FULL_REDUCE' | 'DISCOUNT'

// 优惠券状态
export type CouponStatus = 0 | 1

// 优惠券接口
export interface Coupon {
  id: number
  name: string
  type: CouponType
  typeDesc?: string
  thresholdAmount: number
  discountValue: number
  maxDiscountAmount?: number
  totalCount?: number
  claimedCount: number
  remainingCount?: number
  startTime: string
  endTime: string
  description?: string
  status: CouponStatus
  statusDesc?: string
  isNewUserOnly: number
  isPermanent?: number
  discountDesc?: string
  createdAt: string
  updatedAt: string
  // 统计信息
  claimedCount_stat?: number
  usedCount?: number
  expiredCount?: number
  unusedCount?: number
}

// 优惠券列表响应
export interface CouponListResponse {
  data: Coupon[]
  total: number
  page: number
  size: number
  totalPages: number
}

// 创建优惠券请求
export interface CreateCouponRequest {
  name: string
  type: CouponType
  thresholdAmount?: number
  discountValue: number
  maxDiscountAmount?: number
  totalCount?: number
  startTime: string
  endTime: string
  description?: string
  status?: CouponStatus
  isNewUserOnly?: number
  isPermanent?: number
}

// 更新优惠券请求
export interface UpdateCouponRequest {
  name?: string
  type?: CouponType
  thresholdAmount?: number
  discountValue?: number
  maxDiscountAmount?: number
  startTime?: string
  endTime?: string
  description?: string
  status?: CouponStatus
  isNewUserOnly?: number
  isPermanent?: number
}

// 获取优惠券列表
export const getCoupons = async (params?: {
  page?: number
  size?: number
  keyword?: string
  type?: CouponType
  status?: CouponStatus
  sortBy?: string
  sortOrder?: string
}): Promise<CouponListResponse> => {
  const searchParams = new URLSearchParams()

  if (params?.page !== undefined) searchParams.append('page', params.page.toString())
  if (params?.size !== undefined) searchParams.append('size', params.size.toString())
  if (params?.keyword) searchParams.append('keyword', params.keyword)
  if (params?.type) searchParams.append('type', params.type)
  if (params?.status !== undefined) searchParams.append('status', params.status.toString())
  if (params?.sortBy) searchParams.append('sortBy', params.sortBy)
  if (params?.sortOrder) searchParams.append('sortOrder', params.sortOrder)

  const response = await api.get(`/api/admin/coupons?${searchParams}`)
  return response.data
}

// 获取优惠券详情
export const getCouponDetail = async (id: number): Promise<Coupon> => {
  const response = await api.get(`/api/admin/coupons/${id}`)
  return response.data
}

// 创建优惠券
export const createCoupon = async (data: CreateCouponRequest): Promise<{ message: string; data: number }> => {
  const response = await api.post('/api/admin/coupons', data)
  return response.data
}

// 更新优惠券
export const updateCoupon = async (id: number, data: UpdateCouponRequest): Promise<{ message: string; data: number }> => {
  const response = await api.put(`/api/admin/coupons/${id}`, data)
  return response.data
}

// 删除优惠券
export const deleteCoupon = async (id: number): Promise<{ message: string }> => {
  const response = await api.delete(`/api/admin/coupons/${id}`)
  return response.data
}

// 更新优惠券状态
export const updateCouponStatus = async (id: number, status: CouponStatus): Promise<{ message: string; data: number }> => {
  const response = await api.patch(`/api/admin/coupons/${id}/status`, { status })
  return response.data
}

// 获取优惠券领取记录
export const getCouponClaims = async (id: number, params?: {
  page?: number
  size?: number
}): Promise<{
  data: Array<{
    id: number
    userId: number
    couponId: number
    status: string
    statusDesc?: string
    receivedAt: string
    usedAt?: string
    usedOrderId?: number
    expireAt: string
    isPermanent?: number
  }>
  total: number
  page: number
  size: number
  totalPages: number
}> => {
  const searchParams = new URLSearchParams()
  if (params?.page !== undefined) searchParams.append('page', params.page.toString())
  if (params?.size !== undefined) searchParams.append('size', params.size.toString())

  const response = await api.get(`/api/admin/coupons/${id}/claims?${searchParams}`)
  return response.data
}
