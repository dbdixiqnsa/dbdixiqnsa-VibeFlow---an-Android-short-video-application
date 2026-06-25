import api from './config'

export interface ShopApplication {
  id: number
  userId: number
  merchantType: string
  storeName?: string
  contactName?: string
  contactPhone?: string
  contactEmail?: string
  businessLicenseNo?: string
  legalPersonId?: string
  status: string
  rejectionReason?: string
  assignedReviewerId?: number
  submittedAt?: string
  reviewedAt?: string
  createdAt: string
  updatedAt: string
}

export interface ShopApplicationPage {
  content: ShopApplication[]
  totalElements: number
  totalPages: number
  currentPage: number
  size: number
}

export interface ApproveRequest {
  reason?: string
}

export interface RejectRequest {
  reason: string
}

// 申请材料接口
export interface ShopApplicationDocument {
  id: number
  applicationId: number
  docType?: string
  url: string
  filename?: string
  uploadedBy?: number
  uploadedAt: string
}

// 审批历史接口
export interface ShopApplicationHistory {
  id: number
  applicationId: number
  operatorAdminId?: number
  fromStatus?: string
  toStatus: string
  reason?: string
  note?: string
  createdAt: string
  operatorName?: string // 操作人显示名称
}

/**
 * 获取商家申请列表
 */
export const getShopApplications = async (
  page = 0,
  size = 10,
  status?: string,
  merchantType?: string,
  keyword?: string
): Promise<ShopApplicationPage> => {
  const params = new URLSearchParams({
    page: page.toString(),
    size: size.toString()
  })

  if (status) params.append('status', status)
  if (merchantType) params.append('merchantType', merchantType)
  if (keyword) params.append('keyword', keyword)

  const response = await api.get<ShopApplicationPage>(`/api/admin/shop-applications?${params}`)
  return response.data
}

/**
 * 获取商家申请详情
 */
export const getShopApplication = async (id: number): Promise<ShopApplication> => {
  const response = await api.get<ShopApplication>(`/api/admin/shop-applications/${id}`)
  return response.data
}

/**
 * 批准商家申请
 */
export const approveShopApplication = async (id: number, request?: ApproveRequest): Promise<{ message: string }> => {
  const response = await api.post<{ message: string }>(`/api/admin/shop-applications/${id}/approve`, request || {})
  return response.data
}

/**
 * 拒绝商家申请
 */
export const rejectShopApplication = async (id: number, request: RejectRequest): Promise<{ message: string }> => {
  const response = await api.post<{ message: string }>(`/api/admin/shop-applications/${id}/reject`, request)
  return response.data
}

/**
 * 获取商家申请材料列表
 */
export const getShopApplicationDocuments = async (id: number): Promise<ShopApplicationDocument[]> => {
  const response = await api.get<ShopApplicationDocument[]>(`/api/admin/shop-applications/${id}/documents`)
  return response.data
}

/**
 * 获取商家申请审批历史（分页）
 */
export const getShopApplicationHistory = async (
  id: number,
  page: number = 0,
  size: number = 5
): Promise<{
  content: ShopApplicationHistory[]
  totalElements: number
  totalPages: number
  currentPage: number
  size: number
  hasNext: boolean
}> => {
  const response = await api.get(`/api/admin/shop-applications/${id}/history`, {
    params: { page, size }
  })
  return response.data
}