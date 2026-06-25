// 视频标签管理相关 API
import api from './config'

// 类型定义
export interface VideoTag {
  id?: number
  tagName: string
  tagCategory?: string
  usageCount?: number
  hotLevel?: number
  isSystem?: number
  createdAt?: string
  updatedAt?: string
}

export interface VideoTagPage {
  content: VideoTag[]
  total: number
  page: number
  size: number
  totalPages: number
}

// API 方法
export const videoTagsApi = {
  // 测试接口
  test: async () => {
    const response = await api.get('/api/admin/video-tags/test')
    return response.data
  },

  // 获取视频标签列表（分页）
  getVideoTags: async (page: number = 0, size: number = 20, category?: string, keyword?: string) => {
    const params: any = { page, size }
    if (category) {
      params.category = category
    }
    if (keyword) {
      params.keyword = keyword
    }
    const response = await api.get('/api/admin/video-tags', { params })
    return response.data
  },

  // 获取所有视频标签（供App调用）
  getAllTags: async () => {
    const response = await api.get('/api/admin/video-tags/all')
    return response.data
  },

  // 获取热门标签（供App调用）
  getHotTags: async (minHotLevel?: number) => {
    const params: any = {}
    if (minHotLevel !== undefined) {
      params.minHotLevel = minHotLevel
    }
    const response = await api.get('/api/admin/video-tags/hot', { params })
    return response.data
  },

  // 获取视频标签详情
  getVideoTagById: async (id: number) => {
    const response = await api.get(`/api/admin/video-tags/${id}`)
    return response.data
  },

  // 创建视频标签
  createVideoTag: async (data: { tagName: string; tagCategory?: string; hotLevel?: number }) => {
    const response = await api.post('/api/admin/video-tags', data)
    return response.data
  },

  // 更新视频标签
  updateVideoTag: async (id: number, data: { tagName?: string; tagCategory?: string; hotLevel?: number }) => {
    const response = await api.put(`/api/admin/video-tags/${id}`, data)
    return response.data
  },

  // 删除视频标签
  deleteVideoTag: async (id: number) => {
    const response = await api.delete(`/api/admin/video-tags/${id}`)
    return response.data
  },

  // 批量删除视频标签
  batchDeleteVideoTags: async (ids: number[]) => {
    const response = await api.delete('/api/admin/video-tags/batch', { data: ids })
    return response.data
  }
}

export default videoTagsApi
