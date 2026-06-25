// 视频审核相关 API
import api from './config'

// 类型定义
// 扩展的审核记录类型，包含视频详细信息
export interface VideoAudit {
  id?: number
  videoId: number
  userId: number
  auditStatus: number // 0-待审核，1-审核通过，2-审核拒绝
  auditType?: number
  auditResult?: string
  rejectReason?: string
  auditorId?: number
  auditTime?: string
  auditAdminId?: number
  auditReason?: string
  createTime?: string
  updateTime?: string
  // 视频详细信息
  title?: string
  description?: string
  cover?: string
  videoUrl?: string
  duration?: number
  size?: number
  width?: number
  height?: number
  format?: string
  tags?: string
  status?: number
  privacy?: number
  viewCount?: number
  likeCount?: number
  commentCount?: number
  shareCount?: number
}

export interface VideoInfo {
  id: number
  userId: number
  title: string
  description?: string
  cover?: string
  videoUrl: string
  duration: number
  size: number
  width: number
  height: number
  fps: number
  bitrate: number
  format: string
  tags?: string
  privacy: number
  status: number
  viewCount: number
  likeCount: number
  commentCount: number
  shareCount: number
  auditStatus?: number
  auditTime?: string
  auditReason?: string
  createTime?: string
  updatedAt?: string
}

export interface VideoAuditPage {
  content: VideoAudit[]
  totalElements: number
  totalPages: number
  size: number
  number: number
}

// API 方法
export const videoAuditApi = {
  // 测试接口
  test: async () => {
    const response = await api.get('/api/admin/video-audit/test')
    return response.data
  },

  // 获取待审核列表
  getPendingAudits: async (page: number = 0, size: number = 10) => {
    const response = await api.get('/api/admin/video-audit/pending', {
      params: { page, size }
    })
    return response.data
  },

  // 获取所有审核记录
  getAllAudits: async (page: number = 0, size: number = 10, status?: number, startDate?: string, endDate?: string) => {
    const response = await api.get('/api/admin/video-audit/list', {
      params: { page, size, status, startDate, endDate }
    })
    return response.data
  },

  // 获取审核详情
  getAuditDetail: async (videoId: number) => {
    const response = await api.get(`/api/admin/video-audit/${videoId}`)
    return response.data
  },

  // 审核视频
  auditVideo: async (videoId: number, data: { status: number; reason?: string; auditorId?: number }) => {
    const response = await api.post(`/api/admin/video-audit/${videoId}`, data)
    return response.data
  },

  // 批量审核
  batchAudit: async (videoIds: number[], data: { status: number; reason?: string; auditorId?: number }) => {
    const response = await api.post('/api/admin/video-audit/batch-audit', {
      videoIds,
      ...data
    })
    return response.data
  },

  // 获取审核统计
  getAuditStats: async () => {
    const response = await api.get('/api/admin/video-audit/stats')
    return response.data
  },

  // 获取视频详情
  getVideoDetail: async (videoId: number) => {
    const response = await api.get(`/api/admin/video-audit/video/${videoId}`)
    return response.data
  },

  // 获取用户详情
  getUserDetail: async (userId: number) => {
    const response = await api.get(`/api/admin/bk-users/${userId}`)
    return response.data
  }
}

export default videoAuditApi
