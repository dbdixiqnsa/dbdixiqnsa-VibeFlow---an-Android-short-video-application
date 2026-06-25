// 敏感词管理相关 API
import api from './config'

// 类型定义
export interface SensitiveWord {
  id?: number
  word: string
  category?: string
  status?: number // 0-禁用，1-启用
  createdAt?: string
  updatedAt?: string
}

export interface SensitiveWordPage {
  content: SensitiveWord[]
  total: number
  page: number
  size: number
  totalPages: number
}

export interface CheckSensitiveWordResult {
  hasSensitiveWord: boolean
  sensitiveWords: string[]
}

// API 方法
export const sensitiveWordsApi = {
  // 测试接口
  test: async () => {
    const response = await api.get('/api/admin/sensitive-words/test')
    return response.data
  },

  // 获取敏感词列表（分页）
  getSensitiveWords: async (page: number = 0, size: number = 20, status?: number, keyword?: string) => {
    const params: any = { page, size }
    if (status !== undefined && status !== null) {
      params.status = status
    }
    if (keyword) {
      params.keyword = keyword
    }
    const response = await api.get('/api/admin/sensitive-words', { params })
    return response.data
  },

  // 获取所有启用的敏感词（供App调用）
  getAllEnabledWords: async () => {
    const response = await api.get('/api/admin/sensitive-words/all')
    return response.data
  },

  // 获取敏感词详情
  getSensitiveWordById: async (id: number) => {
    const response = await api.get(`/api/admin/sensitive-words/${id}`)
    return response.data
  },

  // 创建敏感词
  createSensitiveWord: async (data: { word: string; category?: string; status?: number }) => {
    const response = await api.post('/api/admin/sensitive-words', data)
    return response.data
  },

  // 更新敏感词
  updateSensitiveWord: async (id: number, data: { word?: string; category?: string; status?: number }) => {
    const response = await api.put(`/api/admin/sensitive-words/${id}`, data)
    return response.data
  },

  // 删除敏感词
  deleteSensitiveWord: async (id: number) => {
    const response = await api.delete(`/api/admin/sensitive-words/${id}`)
    return response.data
  },

  // 批量删除敏感词
  batchDeleteSensitiveWords: async (ids: number[]) => {
    const response = await api.delete('/api/admin/sensitive-words/batch', { data: ids })
    return response.data
  },

  // 检查文本是否包含敏感词
  checkSensitiveWords: async (text: string) => {
    const response = await api.post('/api/admin/sensitive-words/check', { text })
    return response.data
  }
}

export default sensitiveWordsApi
