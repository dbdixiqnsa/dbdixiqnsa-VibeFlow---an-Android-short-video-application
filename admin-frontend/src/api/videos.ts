// 视频管理相关 API
import api from './config'

// 类型定义
export interface Video {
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
  format?: string
  tags?: string
  privacy: number
  status: number
  auditStatus: number
  auditTime?: string
  auditAdminId?: number
  auditReason?: string
  viewCount?: number
  likeCount?: number
  commentCount?: number
  shareCount?: number
  createdAt: string
  updatedAt?: string
}

export interface VideoPage {
  content: Video[]
  totalElements: number
  totalPages: number
  size: number
  number: number
}

// API 方法
export const videosApi = {
  // 测试接口
  test: async () => {
    const response = await api.get('/api/admin/videos/test')
    return response.data
  },

  // 获取视频列表
  getList: async (params: {
    page?: number
    size?: number
    keyword?: string
    status?: number
    auditStatus?: number
    startDate?: string
    endDate?: string
  }) => {
    const response = await api.get('/api/admin/videos/list', { params })
    return response.data
  },

  // 获取视频详情
  getDetail: async (videoId: number) => {
    const response = await api.get(`/api/admin/videos/${videoId}`)
    return response.data
  },

  // 更新视频信息
  update: async (videoId: number, data: { title?: string; description?: string }) => {
    const response = await api.put(`/api/admin/videos/${videoId}`, data)
    return response.data
  },

  // 下架视频
  takeDown: async (videoId: number, data: { operatorId?: number; reason?: string }) => {
    const response = await api.post(`/api/admin/videos/${videoId}/take-down`, data)
    return response.data
  },

  // 恢复上架
  restore: async (videoId: number, data: { operatorId?: number }) => {
    const response = await api.post(`/api/admin/videos/${videoId}/restore`, data)
    return response.data
  },

  // 删除视频
  delete: async (videoId: number) => {
    const response = await api.delete(`/api/admin/videos/${videoId}`)
    return response.data
  },

  // 获取统计
  getStats: async () => {
    const response = await api.get('/api/admin/videos/stats')
    return response.data
  }
}

export default videosApi
