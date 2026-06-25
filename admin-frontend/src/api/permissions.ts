import api from './config'

// 权限DTO接口
export interface PermissionDTO {
  id: number
  permissionCode: string
  permissionName: string
  description?: string
  module?: string
  resource?: string
  action?: string
  createdAt: string
  updatedAt: string
  roleCount: number
}

// 权限基本信息接口
export interface Permission {
  id: number
  permissionCode: string
  permissionName: string
  description?: string
  module?: string
  resource?: string
  action?: string
  createdAt: string
  updatedAt: string
}

// 创建权限请求接口
export interface CreatePermissionRequest {
  permissionCode: string
  permissionName: string
  description?: string
  module?: string
  resource?: string
  action?: string
}

// 更新权限请求接口
export interface UpdatePermissionRequest {
  permissionName?: string
  description?: string
  module?: string
  resource?: string
  action?: string
}

/**
 * 获取所有权限
 */
export const getAllPermissions = async (): Promise<Permission[]> => {
  const response = await api.get('/api/admin/permissions')
  return response.data
}

/**
 * 获取权限列表（分页）
 */
export const getPermissions = async (
  page = 0,
  size = 10
): Promise<{
  permissions: PermissionDTO[]
  total: number
  page: number
  size: number
  totalPages: number
}> => {
  const params = new URLSearchParams()
  params.append('page', page.toString())
  params.append('size', size.toString())

  const response = await api.get(`/api/admin/permissions/page?${params}`)
  return response.data
}

/**
 * 根据模块获取权限
 */
export const getPermissionsByModule = async (module: string): Promise<Permission[]> => {
  const response = await api.get(`/api/admin/permissions/module/${module}`)
  return response.data
}

/**
 * 获取所有模块
 */
export const getAllModules = async (): Promise<string[]> => {
  const response = await api.get('/api/admin/permissions/modules')
  return response.data
}

/**
 * 创建权限
 */
export const createPermission = async (data: CreatePermissionRequest): Promise<{ message: string; permission: Permission }> => {
  const response = await api.post('/api/admin/permissions', data)
  return response.data
}

/**
 * 更新权限
 */
export const updatePermission = async (id: number, data: UpdatePermissionRequest): Promise<{ message: string; permission: Permission }> => {
  const response = await api.put(`/api/admin/permissions/${id}`, data)
  return response.data
}

/**
 * 删除权限
 */
export const deletePermission = async (id: number): Promise<{ message: string }> => {
  const response = await api.delete(`/api/admin/permissions/${id}`)
  return response.data
}