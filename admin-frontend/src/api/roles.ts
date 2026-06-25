import api from './config'

// 角色DTO接口
export interface RoleDTO {
  id: number
  roleCode: string
  roleName: string
  description?: string
  isSystem: number
  sortOrder: number
  createdAt: string
  updatedAt: string
  permissions: string[]
  permissionNames: string[]
  userCount: number
}

// 角色基本信息接口
export interface Role {
  id: number
  roleCode: string
  roleName: string
  description?: string
  isSystem: number
  sortOrder: number
  createdAt: string
  updatedAt: string
}

// 创建角色请求接口
export interface CreateRoleRequest {
  roleCode: string
  roleName: string
  description?: string
  sortOrder?: number
}

// 更新角色请求接口
export interface UpdateRoleRequest {
  roleName?: string
  description?: string
  sortOrder?: number
}

// 分配权限请求接口
export interface AssignPermissionsRequest {
  permissionIds: number[]
}

/**
 * 获取所有角色
 */
export const getAllRoles = async (): Promise<Role[]> => {
  const response = await api.get('/api/admin/roles')
  return response.data
}

/**
 * 获取角色列表（分页）
 */
export const getRoles = async (
  page = 0,
  size = 10
): Promise<{
  roles: RoleDTO[]
  total: number
  page: number
  size: number
  totalPages: number
}> => {
  const params = new URLSearchParams()
  params.append('page', page.toString())
  params.append('size', size.toString())

  const response = await api.get(`/api/admin/roles/page?${params}`)
  return response.data
}

/**
 * 获取角色详情
 */
export const getRole = async (id: number): Promise<RoleDTO> => {
  const response = await api.get(`/api/admin/roles/${id}`)
  return response.data
}

/**
 * 创建角色
 */
export const createRole = async (data: CreateRoleRequest): Promise<{ message: string; role: Role }> => {
  const response = await api.post('/api/admin/roles', data)
  return response.data
}

/**
 * 更新角色
 */
export const updateRole = async (id: number, data: UpdateRoleRequest): Promise<{ message: string; role: Role }> => {
  const response = await api.put(`/api/admin/roles/${id}`, data)
  return response.data
}

/**
 * 删除角色
 */
export const deleteRole = async (id: number): Promise<{ message: string }> => {
  const response = await api.delete(`/api/admin/roles/${id}`)
  return response.data
}

/**
 * 为角色分配权限
 */
export const assignPermissionsToRole = async (id: number, permissionIds: number[]): Promise<{ message: string }> => {
  const response = await api.post(`/api/admin/roles/${id}/permissions`, { permissionIds })
  return response.data
}