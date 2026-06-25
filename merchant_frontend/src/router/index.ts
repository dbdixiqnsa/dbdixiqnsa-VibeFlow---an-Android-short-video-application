import { createRouter, createWebHistory, type Router } from 'vue-router'
import Login from '../views/Login.vue'
import Layout from '../components/Layout.vue'

// 预加载组件函数（用于用户hover时提前加载）
const preloadOnHover = (component: any) => {
  return () => {
    // 实际加载逻辑
    return component()
  }
}

const routes = [
  {
    path: '/login',
    name: 'login',
    component: Login,
    meta: { requiresAuth: false }
  },
  {
    path: '/',
    component: Layout,
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        redirect: '/dashboard'
      },
      {
        path: '/dashboard',
        name: 'dashboard',
        component: () => import('@/views/Dashboard.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/store',
        name: 'store',
        component: () => import('@/views/StoreInfo.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/categories',
        name: 'categories',
        component: () => import('@/views/CategoryManagement.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/products',
        name: 'products',
        component: () => import('@/views/Products.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/transactions',
        name: 'transactions',
        component: () => import('@/views/Transactions.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/orders',
        name: 'orders',
        component: () => import('@/views/OrderList.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/refunds',
        name: 'refunds',
        component: () => import('@/views/RefundList.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/chats',
        name: 'chats',
        component: () => import('@/views/Chats.vue'),
        meta: { requiresAuth: true }
      },
      {
        path: '/chats/:id',
        name: 'chatDetail',
        component: () => import('@/views/ChatDetail.vue'),
        meta: { requiresAuth: true }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 路由守卫
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('merchant_token')
  const requiresAuth = to.meta.requiresAuth !== false

  if (requiresAuth && !token) {
    next('/login')
  } else if (to.path === '/login' && token) {
    next('/dashboard')
  } else {
    next()
  }
})

// 导出路由实例和预加载函数
export { router }

// 预加载函数（可在Layout.vue中调用）
export const preloadRoute = (path: string) => {
  const route = router.getRoutes().find(r => r.path === path)
  if (route && route.components?.default) {
    // 触发预加载
    const component = route.components.default
    if (typeof component === 'function' && !(component as any).__preloadTriggered) {
      component()
      ;(component as any).__preloadTriggered = true
    }
  }
}

export default router

