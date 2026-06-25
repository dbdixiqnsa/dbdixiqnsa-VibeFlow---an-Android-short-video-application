import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import Login from '../views/Login.vue'
import Dashboard from '../views/Dashboard.vue'
import ShopApplications from '../views/ShopApplications.vue'
import Stores from '../views/Stores.vue'
import Products from '../views/Products.vue'
import Videos from '../views/Videos.vue'
import VideoManagement from '../views/VideoManagement.vue'
import Reports from '../views/Reports.vue'
import Categories from '../views/Categories.vue'
import SensitiveWords from '../views/SensitiveWords.vue'
import VideoTags from '../views/VideoTags.vue'
import UserRateLimits from '../views/UserRateLimits.vue'
import Coupons from '../views/Coupons.vue'

// 定义路由权限要求
const routes = [
  {
    path: '/login',
    name: 'Login',
    component: Login,
    meta: {
      requiresAuth: false,
      title: '登录'
    }
  },
  {
    path: '/',
    name: 'Dashboard',
    component: Dashboard,
    meta: {
      requiresAuth: true,
      permissions: ['system.view'],
      title: '仪表板'
    }
  },
  {
    path: '/shop-applications',
    name: 'ShopApplications',
    component: ShopApplications,
    meta: {
      requiresAuth: true,
      permissions: ['merchant.view'],
      title: '商家申请'
    }
  },
  {
    path: '/stores',
    name: 'Stores',
    component: Stores,
    meta: {
      requiresAuth: true,
      permissions: ['merchant.view'],
      title: '商家管理'
    }
  },
  {
    path: '/products',
    name: 'Products',
    component: Products,
    meta: {
      requiresAuth: true,
      permissions: ['system.view'],
      title: '商品管理'
    }
  },
  {
    path: '/videos',
    name: 'Videos',
    component: Videos,
    meta: {
      requiresAuth: true,
      permissions: ['video.view'],
      title: '视频审核'
    }
  },
  {
    path: '/video-management',
    name: 'VideoManagement',
    component: VideoManagement,
    meta: {
      requiresAuth: true,
      permissions: ['video.view'],
      title: '视频管理'
    }
  },
  {
    path: '/reports',
    name: 'Reports',
    component: Reports,
    meta: {
      requiresAuth: true,
      permissions: ['report.view'],
      title: '举报管理'
    }
  },
  {
    path: '/categories',
    name: 'Categories',
    component: Categories,
    meta: {
      requiresAuth: true,
      permissions: ['system.view'],
      title: '商品分类'
    }
  },
  {
    path: '/sensitive-words',
    name: 'SensitiveWords',
    component: SensitiveWords,
    meta: {
      requiresAuth: true,
      permissions: ['system.view'],
      title: '敏感词管理'
    }
  },
  {
    path: '/video-tags',
    name: 'VideoTags',
    component: VideoTags,
    meta: {
      requiresAuth: true,
      permissions: ['video.view'],
      title: '视频标签管理'
    }
  },
  {
    path: '/user-rate-limits',
    name: 'UserRateLimits',
    component: UserRateLimits,
    meta: {
      requiresAuth: true,
      permissions: ['system.view'],
      title: '用户管理'
    }
  },
  {
    path: '/coupons',
    name: 'Coupons',
    component: Coupons,
    meta: {
      requiresAuth: true,
      permissions: ['system.view'],
      title: '优惠券管理'
    }
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes
})

// 路由守卫 - 基于RBAC权限系统
router.beforeEach(async (to, from, next) => {
  const authStore = useAuthStore()

  // 设置页面标题
  if (to.meta.title) {
    document.title = `${to.meta.title} - 后台管理系统`
  }

  // 检查是否需要认证
  if (to.meta.requiresAuth) {
    // 如果未登录，重定向到登录页
    if (!authStore.isAuthenticated) {
      next('/login')
      return
    }

    // 确保认证信息已初始化（页面刷新后需要重新获取用户信息）
    if (!authStore.isAuthInitialized) {
      try {
        await authStore.initializeAuth()
      } catch (error) {
        console.error('初始化认证失败:', error)
        next('/login')
        return
      }
    }

    // 检查权限要求
    const requiredPermissions = to.meta.permissions as string[]
    if (requiredPermissions && requiredPermissions.length > 0) {
      // 如果用户不是超级管理员，检查是否有所需权限
      if (!authStore.isSuperAdmin && !authStore.hasAnyPermission(requiredPermissions)) {
        console.warn('权限不足，无法访问该页面:', to.path, '需要权限:', requiredPermissions)
        // 清空本地缓存的token
        authStore.logout()
        // 跳转到登录页并附带原因
        next({
          path: '/login',
          query: { reason: 'no_permission', required: requiredPermissions.join(',') }
        })
        return
      }
    }
  } else {
    // 如果是登录页且已登录，重定向到仪表板
    if (to.path === '/login' && authStore.isAuthenticated) {
      next('/')
      return
    }
  }

  next()
})

export default router
