import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

// 管理员用户信息接口
export interface AdminUser {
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

// 权限检查结果接口
export interface PermissionCheck {
  hasPermission: boolean
  hasAnyPermission: boolean
  hasAllPermissions: boolean
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(localStorage.getItem('token'))
  const user = ref<AdminUser | null>(null)
  const isAuthInitialized = ref(false)

  // 计算属性
  const isAuthenticated = computed(() => !!token.value)
  const isSuperAdmin = computed(() => {
    const superAdminValue = user.value?.isSuperAdmin
    return superAdminValue === 1 || superAdminValue === 'super_admin' || superAdminValue === true
  })
  const userRoles = computed(() => user.value?.roles || [])
  const userPermissions = computed(() => user.value?.permissions || [])
  const displayName = computed(() => user.value?.displayName || user.value?.username || '')

  // 设置token
  const setToken = (newToken: string) => {
    token.value = newToken
    localStorage.setItem('token', newToken)
  }

  // 设置用户信息
  const setUser = (userData: AdminUser) => {
    console.log('💾 保存用户信息到store:', {
      username: userData.username,
      isSuperAdmin: userData.isSuperAdmin,
      isSuperAdminType: typeof userData.isSuperAdmin,
      roles: userData.roles,
      permissions: userData.permissions,
      permissionsCount: userData.permissions?.length || 0
    })
    user.value = userData

    // 验证数据是否正确保存
    console.log('✅ store数据验证:', {
      isSuperAdmin: isSuperAdmin.value,
      userPermissions: userPermissions.value,
      userRoles: userRoles.value
    })
  }

  // 登出
  const logout = () => {
    token.value = null
    user.value = null
    localStorage.removeItem('token')
  }

  // 检查是否有指定权限
  const hasPermission = (permission: string): boolean => {
    if (isSuperAdmin.value) return true
    return userPermissions.value.includes(permission)
  }

  // 检查是否有任意一个权限
  const hasAnyPermission = (permissions: string[]): boolean => {
    if (isSuperAdmin.value) return true
    return permissions.some(permission => userPermissions.value.includes(permission))
  }

  // 检查是否有所有权限
  const hasAllPermissions = (permissions: string[]): boolean => {
    if (isSuperAdmin.value) return true
    return permissions.every(permission => userPermissions.value.includes(permission))
  }

  // 检查是否有指定角色
  const hasRole = (role: string): boolean => {
    if (isSuperAdmin.value) return true
    return userRoles.value.includes(role)
  }

  // 检查是否有任意一个角色
  const hasAnyRole = (roles: string[]): boolean => {
    if (isSuperAdmin.value) return true
    return roles.some(role => userRoles.value.includes(role))
  }

  // 权限检查（返回详细结果）
  const checkPermission = (permission: string): PermissionCheck => {
    const hasPerm = hasPermission(permission)
    return {
      hasPermission: hasPerm,
      hasAnyPermission: hasPerm,
      hasAllPermissions: hasPerm
    }
  }

  // 多个权限检查
  const checkPermissions = (permissions: string[]): PermissionCheck => {
    return {
      hasPermission: false, // 单个权限检查不适用
      hasAnyPermission: hasAnyPermission(permissions),
      hasAllPermissions: hasAllPermissions(permissions)
    }
  }

  // 初始化认证状态
  const initializeAuth = async () => {
    // 如果已经初始化，直接返回
    if (isAuthInitialized.value) {
      return
    }

    const savedToken = localStorage.getItem('token')
    if (savedToken) {
      token.value = savedToken
      // 如果有token，尝试获取用户信息
      try {
        const { getCurrentUser } = await import('@/api/auth')
        const userInfo = await getCurrentUser()
        setUser(userInfo)
        isAuthInitialized.value = true
        console.log('🔄 页面刷新后重新获取用户信息成功:', {
          username: userInfo.username,
          isSuperAdmin: userInfo.isSuperAdmin,
          roles: userInfo.roles
        })
      } catch (error) {
        console.error('❌ 获取用户信息失败:', error)
        // 如果获取用户信息失败，清除token
        logout()
        isAuthInitialized.value = true // 即使失败也标记为已初始化，避免无限重试
        throw error // 重新抛出错误，让调用方处理
      }
    } else {
      isAuthInitialized.value = true // 没有token也标记为已初始化
    }
  }

  return {
    // 状态
    token,
    user,
    isAuthInitialized,

    // 计算属性
    isAuthenticated,
    isSuperAdmin,
    userRoles,
    userPermissions,
    displayName,

    // 方法
    setToken,
    setUser,
    logout,
    hasPermission,
    hasAnyPermission,
    hasAllPermissions,
    hasRole,
    hasAnyRole,
    checkPermission,
    checkPermissions,
    initializeAuth
  }
})