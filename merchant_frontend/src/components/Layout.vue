<template>
  <div class="layout">
    <el-container style="height: 100vh; border: none; outline: none;">
      <!-- 侧边栏 -->
      <el-aside width="200px" class="sidebar">
        <div class="sidebar-header">
          <h3>商家后台</h3>
          <p class="store-name">{{ storeInfo?.name }}</p>
        </div>

        <el-menu
          :default-active="$route.path"
          class="sidebar-menu"
          @select="handleMenuSelect"
          @mouseenter="handleMenuMouseEnter"
        >
          <el-menu-item index="/dashboard" @mouseenter="handleMenuMouseEnter('/dashboard')">
            <el-icon><HomeFilled /></el-icon>
            <span>概览</span>
          </el-menu-item>

          <el-menu-item index="/store" @mouseenter="handleMenuMouseEnter('/store')">
            <el-icon><Shop /></el-icon>
            <span>店铺信息</span>
          </el-menu-item>

          <el-menu-item index="/categories" @mouseenter="handleMenuMouseEnter('/categories')">
            <el-icon><Grid /></el-icon>
            <span>分类管理</span>
          </el-menu-item>

          <el-menu-item index="/products" @mouseenter="handleMenuMouseEnter('/products')">
            <el-icon><Box /></el-icon>
            <span>商品管理</span>
          </el-menu-item>

          <el-menu-item index="/transactions" @mouseenter="handleMenuMouseEnter('/transactions')">
            <el-icon><Money /></el-icon>
            <span>流水查询</span>
          </el-menu-item>

          <el-menu-item index="/orders" @mouseenter="handleMenuMouseEnter('/orders')">
            <el-icon><List /></el-icon>
            <span>订单管理</span>
          </el-menu-item>

          <el-menu-item index="/refunds" @mouseenter="handleMenuMouseEnter('/refunds')">
            <el-icon><Wallet /></el-icon>
            <span>退款管理</span>
          </el-menu-item>

          <el-menu-item index="/chats" @mouseenter="handleMenuMouseEnter('/chats')">
            <el-icon><ChatDotRound /></el-icon>
            <span style="display:flex;align-items:center;gap:8px;">
              <span>用户沟通</span>
              <el-badge v-if="unreadTotal > 0" :value="badgeText(unreadTotal)" class="nav-badge"></el-badge>
            </span>
          </el-menu-item>
        </el-menu>

        <div class="sidebar-footer">
          <el-button type="text" @click="handleLogout" class="logout-btn">
            <el-icon><SwitchButton /></el-icon>
            退出登录
          </el-button>
        </div>
      </el-aside>

      <!-- 主内容区 -->
      <el-container>
        <el-header class="main-header">
          <div class="header-content">
            <h2>{{ getPageTitle() }}</h2>
            <div class="header-actions">
              <el-tag :type="getStatusType(storeInfo?.status)">
                {{ getStatusText(storeInfo?.status) }}
              </el-tag>
            </div>
          </div>
        </el-header>

        <el-main class="main-content">
          <router-view />
        </el-main>
      </el-container>
    </el-container>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  HomeFilled,
  Shop,
  Grid,
  Box,
  Money,
  SwitchButton,
  ChatDotRound,
  Wallet,
  List
} from '@element-plus/icons-vue'
import { authApi } from '../api/auth'
import { chatApi } from '../api/chat'
import { preloadRoute } from '../router'

const router = useRouter()
const storeInfo = ref<any>(null)
const unreadTotal = ref(0)

// 店铺状态检查定时器
let storeStatusCheckTimer: any = null
const STORE_STATUS_CHECK_INTERVAL = 10000 // 每10秒检查一次店铺状态

// 启动店铺状态检查
const startStoreStatusCheck = () => {
  // 清除已有的定时器
  if (storeStatusCheckTimer) {
    clearInterval(storeStatusCheckTimer)
  }
  // 每隔10秒检查店铺状态
  storeStatusCheckTimer = setInterval(async () => {
    try {
      const result = await authApi.checkStoreStatus()
      if (result.status !== 'ACTIVE') {
        // 店铺状态异常，停止检查
        if (storeStatusCheckTimer) {
          clearInterval(storeStatusCheckTimer)
          storeStatusCheckTimer = null
        }

        // 更新localStorage中的店铺状态
        const currentStore = localStorage.getItem('merchant_store')
        if (currentStore) {
          try {
            const store = JSON.parse(currentStore)
            store.status = result.status
            localStorage.setItem('merchant_store', JSON.stringify(store))
          } catch (_) {}
        }

        // 显示提示
        let message = '商家账号状态异常'
        if (result.status === 'SUSPENDED') {
          message = '您的商家账号已被暂停，如有疑问请联系客服'
        } else if (result.status === 'CLOSED') {
          message = '您的商家账号已被关闭'
        }

        ElMessageBox.alert(message, '账号状态异常', {
          confirmButtonText: '确定',
          type: 'warning'
        }).then(() => {
          // 清除登录状态并跳转
          localStorage.removeItem('merchant_token')
          localStorage.removeItem('merchant_store')
          router.push('/login?banned=1&message=' + encodeURIComponent(message))
        }).catch(() => {
          // 用户可能点击了关闭按钮，同样跳转
          localStorage.removeItem('merchant_token')
          localStorage.removeItem('merchant_store')
          router.push('/login')
        })
      }
    } catch (error: any) {
      // 如果是403（店铺被封禁）或者401（未登录），直接处理
      const status = error.response?.status
      if (status === 403 || status === 401) {
        if (storeStatusCheckTimer) {
          clearInterval(storeStatusCheckTimer)
          storeStatusCheckTimer = null
        }
        localStorage.removeItem('merchant_token')
        localStorage.removeItem('merchant_store')
        router.push('/login')
      }
      // 其他错误不处理（可能是网络问题等）
    }
  }, STORE_STATUS_CHECK_INTERVAL)
}

const getPageTitle = () => {
  const route = router.currentRoute.value
  const titles: Record<string, string> = {
    '/dashboard': '概览',
    '/store': '店铺信息',
    '/categories': '分类管理',
    '/products': '商品管理',
    '/transactions': '流水查询',
    '/orders': '订单管理',
    '/refunds': '退款管理',
    '/chats': '用户沟通'
  }
  // handle chat list and chat detail paths (e.g. /chats or /chats/:id)
  try {
    if (route.path && route.path.startsWith('/chats')) {
      const me = getCurrentUserDisplayName()
      return me ? `用户沟通 / ${me}` : '用户沟通'
    }
  } catch (_) {}
  return titles[route.path] || '商家后台'
}

const getCurrentUserDisplayName = () => {
  try {
    // try merchant_store first
    const storeRaw = localStorage.getItem('merchant_store')
    if (storeRaw) {
      try {
        const store = JSON.parse(storeRaw)
        const cand = store?.userDisplayName || store?.displayName || store?.merchantName || store?.name
        if (cand) return String(cand)
      } catch (_) {}
    }
    // try other common keys
    const keys = ['merchant_user_displayName', 'merchant_user_nickname', 'merchant_user_name', 'merchant_user']
    for (const k of keys) {
      const raw = localStorage.getItem(k)
      if (raw && raw.trim()) return raw
    }
    // try parse token
    const token = localStorage.getItem('merchant_token') || ''
    if (token) {
      const parts = token.split('.')
      if (parts.length >= 2) {
        const payload = JSON.parse(atob(parts[1]))
        const cand = payload.displayName || payload.nickname || payload.name || payload.userName || payload.sub
        if (cand) return String(cand)
      }
    }
  } catch (_) {}
  return ''
}

const getStatusType = (status?: string) => {
  switch (status) {
    case 'ACTIVE': return 'success'
    case 'SUSPENDED': return 'warning'
    case 'CLOSED': return 'danger'
    default: return ''
  }
}

const getStatusText = (status?: string) => {
  switch (status) {
    case 'ACTIVE': return '正常营业'
    case 'SUSPENDED': return '暂停营业'
    case 'CLOSED': return '已关闭'
    default: return '未知状态'
  }
}

const handleMenuSelect = (index: string) => {
  router.push(index)
}

// 菜单hover预加载（用户hover时就开始加载页面）
const handleMenuMouseEnter = (index: string) => {
  // 只有当用户真正要跳转到该页面时才预加载
  // 使用 requestIdleCallback 避免影响当前页面交互
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
      preloadRoute(index)
    }, { timeout: 100 })
  }
}

const handleLogout = async () => {
  try {
    await ElMessageBox.confirm('确定要退出登录吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })

    localStorage.removeItem('merchant_token')
    localStorage.removeItem('merchant_store')
    router.push('/login')
  } catch {
    // 用户取消操作
  }
}

const loadStoreInfo = async () => {
  try {
    const response = await authApi.getStoreInfo()
    storeInfo.value = response
  } catch (error) {
    console.error('加载店铺信息失败:', error)
  }
}

onMounted(() => {
  // 从localStorage加载店铺信息（立即显示，避免白屏）
  const storeData = localStorage.getItem('merchant_store')
  if (storeData) {
    try {
      storeInfo.value = JSON.parse(storeData)
    } catch (error) {
      console.error('解析店铺信息失败:', error)
    }
  }

  // 启动店铺状态检查（实时检测封禁）
  startStoreStatusCheck()

  // 延迟加载非关键数据，避免阻塞页面渲染
  // 使用 requestIdleCallback 或 setTimeout 延迟加载
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
      loadStoreInfoDebounced()
    }, { timeout: 1000 })
  } else {
    setTimeout(() => {
      loadStoreInfoDebounced()
    }, 100)
  }

  // 同样延迟加载未读消息数
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
      try {
        refreshUnreadTotal()
      } catch (_) {}
    }, { timeout: 1500 })
  } else {
    setTimeout(() => {
  try {
    refreshUnreadTotal()
  } catch (_) {}
    }, 500)
  }

  // Debounce timer to avoid racing between local session updates and compact API
  window.addEventListener('chat:merchant_unread_update', handleUnreadUpdate as EventListener)
  window.addEventListener('chat:messages_read', handleUnreadUpdate as EventListener)
  window.addEventListener('chat:message', handleUnreadUpdate as EventListener)
  // Listen for lightweight local total updates emitted by Chats.vue to avoid extra API calls
  window.addEventListener('chat:unread_total_updated', onUnreadTotalUpdated as EventListener)
})

onUnmounted(() => {
  // 停止店铺状态检查
  if (storeStatusCheckTimer) {
    clearInterval(storeStatusCheckTimer)
    storeStatusCheckTimer = null
  }

  window.removeEventListener('chat:merchant_unread_update', handleUnreadUpdate as EventListener)
  window.removeEventListener('chat:messages_read', handleUnreadUpdate as EventListener)
  window.removeEventListener('chat:message', handleUnreadUpdate as EventListener)
  window.removeEventListener('chat:unread_total_updated', onUnreadTotalUpdated as EventListener)
})

// 防抖版本的加载店铺信息（用于延迟加载）
let loadStoreInfoDebouncedTimer: any = null
const loadStoreInfoDebounced = () => {
  if (loadStoreInfoDebouncedTimer) {
    clearTimeout(loadStoreInfoDebouncedTimer)
  }
  loadStoreInfoDebouncedTimer = setTimeout(() => {
    loadStoreInfo()
  }, 300)
}

// Debounce timer for unread updates
let refreshDebounceTimer: any = null

// 聊天未读消息更新处理
const handleUnreadUpdate = (e: any) => {
  try {
    const payload = e?.detail || {}
    const unreadFromPayload = payload.unreadCountMerchant ?? payload.unread_count_merchant ?? null
    if (unreadFromPayload != null) {
      unreadTotal.value = Number(unreadFromPayload)
      return
    }
    if (refreshDebounceTimer) clearTimeout(refreshDebounceTimer)
    refreshDebounceTimer = setTimeout(() => {
      try { refreshUnreadTotal() } catch (_) {}
    }, 300)
  } catch (err) {
    console.error('handleUnreadUpdate error', err)
  }
}

// 本地未读总数更新处理
const onUnreadTotalUpdated = (e: any) => {
  try {
    const total = e?.detail?.total ?? 0
    unreadTotal.value = Number(total)
  } catch (_) {}
}

const badgeText = (count: number) => {
  if (!count) return ''
  if (count > 99) return '99+'
  return String(count)
}

const refreshUnreadTotal = async () => {
  try {
    const storeRaw = localStorage.getItem('merchant_store')
    const store = storeRaw ? JSON.parse(storeRaw) : null
    const storeId = store?.id || store?.storeId || store?.store_id
    // determine ownerId with multiple fallbacks
    const ownerId = store?.userId || store?.user_id || store?.ownerUserId || Number(localStorage.getItem('merchant_user_id') || 0) || null
    if (!storeId && !ownerId) return
    // Prefer calling a compact API that returns only the total unread count to avoid fetching entire sessions list.
    try {
      const r = await chatApi.getUnreadTotal(storeId || ownerId)
      let total = 0
      if (r == null) {
        total = 0
      } else if (typeof r === 'number') {
        total = r
      } else if (r.unreadTotal != null) {
        total = Number(r.unreadTotal)
      } else if (r.unread_total != null) {
        total = Number(r.unread_total)
      } else if (r.total != null) {
        total = Number(r.total)
      } else {
        // fallback: try fetching sessions if compact endpoint unexpectedly missing
        const res = await chatApi.getSessions(storeId || ownerId, 0, 200)
        if (Array.isArray(res)) {
          total = 0
          for (const s of res) {
            total += Number(s.unreadCountMerchant || s.unread_count_merchant || 0)
          }
        }
      }
      unreadTotal.value = total
      console.debug('[chat] refreshUnreadTotal computed', { ownerId, storeId, total })
    } catch (e) {
      console.error('refreshUnreadTotal compact API failed, falling back to sessions fetch', e)
      // fallback: fetch sessions list
      try {
        const res = await chatApi.getSessions(storeId || ownerId, 0, 200)
        if (Array.isArray(res)) {
          let total = 0
          for (const s of res) {
            const unreadMerchant = Number(s.unreadCountMerchant || s.unread_count_merchant || 0)
            total += unreadMerchant
          }
          unreadTotal.value = total
          console.debug('[chat] refreshUnreadTotal fallback computed', { ownerId, storeId, total, sessionsReturned: res.length })
        }
      } catch (_e) {
        console.error('refreshUnreadTotal fallback failed', _e)
      }
    }
  } catch (e) {
    console.error('refreshUnreadTotal error', e)
  }
}
</script>

<style scoped>
.layout {
  background-color: #f5f5f5;
}

.sidebar {
  background-color: #001529;
  border-right: 1px solid #e8e8e8;
  position: relative;
}

.sidebar-header {
  padding: 20px;
  border-bottom: 1px solid #2c3e50;
  color: white;
}

.sidebar-header h3 {
  margin: 0 0 8px 0;
  font-size: 18px;
}

.store-name {
  margin: 0;
  font-size: 14px;
  color: #a0a0a0;
}

.sidebar-menu {
  border-right: none;
  background-color: transparent;
}

.sidebar-menu :deep(.el-menu-item) {
  color: #b0b0b0;
  border-bottom: 1px solid #2c3e50;
}

.sidebar-menu :deep(.el-menu-item:hover) {
  background-color: #1890ff;
  color: white;
}

.sidebar-menu :deep(.el-menu-item.is-active) {
  background-color: #1890ff;
  color: white;
}

.sidebar-footer {
  position: absolute;
  bottom: 0;
  width: 100%;
  padding: 16px;
  border-top: none;
  background-color: #001529;
}

.logout-btn {
  color: #b0b0b0;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  padding-left: 12px;
  box-sizing: border-box;
}

.logout-btn:hover {
  color: #ff4d4f;
}

.main-header {
  background-color: white;
  border-bottom: 1px solid #e8e8e8;
  padding: 0 24px;
  display: flex;
  align-items: center;
}

.header-content {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;
}

.header-content h2 {
  margin: 0;
  color: #262626;
}

.header-actions {
  display: flex;
  gap: 16px;
}

.main-content {
  padding: 24px;
  background-color: #f5f5f5;
  border-bottom: none !important;
  margin-bottom: 0 !important;
}

/* 确保整个布局没有底部边框 */
.layout {
  border-bottom: none !important;
  margin-bottom: 0 !important;
  padding-bottom: 0 !important;
}
/* 导航栏右侧红点对齐修正 */
.nav-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  /* 保持与文本垂直居中，避免基线对齐导致偏下 */
  vertical-align: middle;
  height: auto;
}
.nav-badge .el-badge__content {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 1;
  transform: translateY(0);
  vertical-align: middle;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
}
</style>