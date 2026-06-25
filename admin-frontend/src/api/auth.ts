import api from './config'

// 登录请求接口
export interface LoginRequest {
  username: string
  password: string
}

// 登录响应接口
export interface LoginResponse {
  id: number
  username: string
  displayName: string
  email: string
  avatar?: string
  isSuperAdmin: number
  roles: string[]
  permissions: string[]
  token: string
}

// 注册请求接口
export interface RegisterRequest {
  username: string
  password: string
  confirmPassword: string
  displayName: string
  email?: string
  phone?: string
}

// 注册响应接口
export interface RegisterResponse {
  message: string
  user: {
    id: number
    username: string
    displayName: string
    email: string
    phone?: string
    isActive: number
    isSuperAdmin: number
  }
}

// 当前用户信息接口
export interface CurrentUserInfo {
  id: number
  username: string
  displayName: string
  email: string
  phone?: string
  avatar?: string
  isActive: number
  isSuperAdmin: number
  lastLoginAt?: string
  lastLoginIp?: string
  loginCount?: number
  createdAt: string
  updatedAt: string
  roles: string[]
  permissions: string[]
}

// API响应接口
export interface ApiResponse<T> {
  data?: T
  message?: string
  error?: string
}

// 分页响应接口
export interface PageResponse<T> {
  users?: T[]
  roles?: T[]
  permissions?: T[]
  total: number
  page: number
  size: number
  totalPages: number
}

/**
 * 管理员登录
 */
export const login = async (credentials: LoginRequest): Promise<LoginResponse> => {
  const response = await api.post<LoginResponse>('/api/admin/auth/login', credentials)
  return response.data
}

/**
 * 管理员注册
 */
export const register = async (credentials: RegisterRequest): Promise<RegisterResponse> => {
  const response = await api.post<RegisterResponse>('/api/admin/auth/register', credentials)
  return response.data
}

/**
 * 获取当前用户信息
 */
export const getCurrentUser = async (): Promise<CurrentUserInfo> => {
  const response = await api.get<CurrentUserInfo>('/api/admin/auth/me')
  return response.data
}

/**
 * 刷新Token
 */
export const refreshToken = async (): Promise<{ token: string }> => {
  const response = await api.post<{ token: string }>('/api/admin/auth/refresh-token')
  return response.data
}