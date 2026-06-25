import api from './config'

// 举报接口
export interface Report {
  id: number
  reporterId: number
  type: number
  typeName: string
  targetId: number
  reason: number
  reasonName: string
  description: string
  status: number
  statusName: string
  handlerId?: number
  handleResult?: string
  penalty?: number
  penaltyName?: string
  createdAt: string
  updatedAt?: string
}

// 举报人信息
export interface ReporterInfo {
  id: number
  username: string
  nickname: string
  avatar?: string
}

// 被举报对象信息
export interface TargetInfo {
  id: number
  type: string
  title?: string
  cover?: string
  videoUrl?: string
  status?: number
  userId?: number
  username?: string
  nickname?: string
  avatar?: string
  commentId?: number
  liveId?: number
}

// 举报详情
export interface ReportDetail extends Report {
  reporter?: ReporterInfo
  target?: TargetInfo
}

// 视频信息
export interface Video {
  id: number
  userId: number
  title: string
  description?: string
  cover?: string
  videoUrl?: string
  duration?: number
  status: number
  statusName?: string
  viewCount?: number
  likeCount?: number
  commentCount?: number
  createdAt: string
  updatedAt?: string
  user?: {
    id: number
    username: string
    nickname: string
    avatar?: string
    status: number
  }
}

// 用户信息
export interface User {
  id: number
  username: string
  nickname: string
  avatar?: string
  status: number
}

// 举报列表响应接口
export interface ReportsResponse {
  data: Report[]
  total: number
  page: number
  size: number
  totalPages: number
}

// 获取举报列表
export const getReports = async (params?: {
  page?: number
  size?: number
  type?: number
  status?: number
  reason?: number
  keyword?: string
  sortBy?: string
  sortOrder?: string
}): Promise<ReportsResponse> => {
  const searchParams = new URLSearchParams()

  if (params?.page !== undefined) searchParams.append('page', params.page.toString())
  if (params?.size !== undefined) searchParams.append('size', params.size.toString())
  if (params?.type !== undefined) searchParams.append('type', params.type.toString())
  if (params?.status !== undefined) searchParams.append('status', params.status.toString())
  if (params?.reason !== undefined) searchParams.append('reason', params.reason.toString())
  if (params?.keyword) searchParams.append('keyword', params.keyword)
  if (params?.sortBy) searchParams.append('sortBy', params.sortBy)
  if (params?.sortOrder) searchParams.append('sortOrder', params.sortOrder)

  const response = await api.get(`/api/admin/reports?${searchParams}`)
  return response.data
}

// 获取举报详情
export const getReportDetail = async (id: number): Promise<ReportDetail> => {
  const response = await api.get(`/api/admin/reports/${id}`)
  return response.data
}

// 处理举报
export const handleReport = async (id: number, data: {
  status: number
  handleResult?: string
  penalty?: number
}): Promise<any> => {
  const response = await api.post(`/api/admin/reports/${id}/handle`, data)
  return response.data
}

// 视频下架
export const offlineVideo = async (reportId: number, videoId: number): Promise<any> => {
  const response = await api.put(`/api/admin/reports/${reportId}/video/offline`, { videoId })
  return response.data
}

// 视频删除
export const deleteVideo = async (reportId: number, videoId: number): Promise<any> => {
  const response = await api.delete(`/api/admin/reports/${reportId}/video`, { data: { videoId } })
  return response.data
}

// 编辑视频信息（使用视频审核管理接口）
export const updateVideo = async (reportId: number, data: {
  videoId: number
  title?: string
  description?: string
}): Promise<any> => {
  const response = await api.put(`/api/admin/video-audit/video/${data.videoId}`, {
    title: data.title,
    description: data.description
  })
  return response.data
}

// 封禁用户
export const banUser = async (reportId: number, userId: number): Promise<any> => {
  const response = await api.post(`/api/admin/reports/${reportId}/ban-user`, { userId })
  return response.data
}

// 恢复用户
export const unbanUser = async (reportId: number, userId: number): Promise<any> => {
  const response = await api.post(`/api/admin/reports/${reportId}/unban-user`, { userId })
  return response.data
}

// 恢复视频上架
export const restoreVideo = async (reportId: number, videoId: number): Promise<any> => {
  const response = await api.put(`/api/admin/reports/${reportId}/video/restore`, { videoId })
  return response.data
}

// 获取视频详情
export const getVideoDetail = async (videoId: number): Promise<Video> => {
  const response = await api.get(`/api/admin/reports/video/${videoId}`)
  return response.data
}
