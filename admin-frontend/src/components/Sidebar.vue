<template>
  <div class="sidebar-container">
    <!-- 侧边栏头部 -->
    <div class="sidebar-header">
      <div class="logo-section">
        <!-- 折叠按钮 -->
        <button
          @click="$emit('toggle')"
          class="collapse-btn"
          :title="collapsed ? '展开侧边栏' : '收起侧边栏'"
        >
          <component :is="collapsed ? MenuUnfoldOutlined : MenuFoldOutlined" />
        </button>

        <!-- 抖音图标 -->
        <div class="logo-icon">
          <svg viewBox="0 0 24 24" fill="currentColor">
            <path d="M12.525.02c1.31-.02 2.61-.01 3.91-.02.08 1.53.63 3.09 1.75 4.17 1.12 1.11 2.7 1.62 4.24 1.79v4.03c-1.44-.05-2.89-.35-4.2-.97-.57-.26-1.1-.59-1.62-.93-.01 2.92.01 5.84-.02 8.75-.08 1.4-.54 2.79-1.35 3.94-1.31 1.92-3.58 3.17-5.91 3.21-1.43.08-2.86-.31-4.08-1.03-2.02-1.19-3.44-3.37-3.65-5.71-.02-.5-.03-1-.01-1.49.18-1.9 1.12-3.72 2.58-4.96 1.66-1.44 3.98-2.13 6.15-1.72.02 1.48-.04 2.96-.04 4.44-.99-.32-2.15-.23-3.02.37-.63.41-1.11 1.04-1.36 1.75-.21.51-.15 1.07-.14 1.61.24 1.64 1.82 3.02 3.5 2.87 1.12-.01 2.19-.66 2.77-1.61.19-.33.4-.67.41-1.06.1-1.79.06-3.57.07-5.36.01-4.03-.01-8.05.02-12.07z"/>
          </svg>
        </div>
        <span v-if="!collapsed" class="logo-text">后台</span>
      </div>
    </div>

    <!-- 菜单列表 -->
    <nav class="sidebar-nav">
      <ul class="menu-list">
        <li v-for="item in visibleMenuItems" :key="item.path" class="menu-item">
          <router-link
            :to="item.path"
            :class="[
              'menu-link',
              { 'menu-link-active': $route.path === item.path }
            ]"
          >
            <div class="menu-icon">
              <component :is="item.iconComponent" />
            </div>
            <span v-if="!collapsed" class="menu-text">{{ item.title }}</span>
          </router-link>
        </li>
      </ul>
    </nav>

    <!-- 底部用户信息 -->
    <div class="sidebar-footer">
      <div class="user-info">
        <div class="user-avatar">
          <UserOutlined />
        </div>
        <div v-if="!collapsed" class="user-details">
          <div class="user-name">{{ authStore.displayName }}</div>
          <div class="user-role">{{ authStore.isSuperAdmin ? '超级管理员' : '管理员' }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import {
  DashboardOutlined,
  ShopOutlined,
  AppstoreOutlined,
  VideoCameraOutlined,
  ExclamationCircleOutlined,
  UserOutlined,
  MenuFoldOutlined,
  MenuUnfoldOutlined,
  TagsOutlined,
  ShopFilled,
  WarningOutlined,
  ThunderboltOutlined,
  GiftOutlined
} from '@ant-design/icons-vue'

interface Props {
  collapsed: boolean
}

const props = defineProps<Props>()

const emit = defineEmits<{
  toggle: []
}>()

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

// 菜单状态
const selectedKeys = ref([route.path])
const openKeys = ref<string[]>([])

// 菜单配置
const menuItems = [
  {
    path: '/',
    title: '仪表板',
    iconComponent: DashboardOutlined,
    permissions: ['system.view']
  },
  {
    path: '/shop-applications',
    title: '商家申请',
    iconComponent: ShopOutlined,
    permissions: ['merchant.view']
  },
  {
    path: '/stores',
    title: '商家管理',
    iconComponent: ShopFilled,
    permissions: ['merchant.view']
  },
  {
    path: '/products',
    title: '商品管理',
    iconComponent: AppstoreOutlined,
    permissions: ['system.view']
  },
  {
    path: '/categories',
    title: '商品分类',
    iconComponent: TagsOutlined,
    permissions: ['system.view']
  },
  {
    path: '/videos',
    title: '视频审核',
    iconComponent: VideoCameraOutlined,
    permissions: ['video.view']
  },
  {
    path: '/video-management',
    title: '视频管理',
    iconComponent: VideoCameraOutlined,
    permissions: ['video.view']
  },
  {
    path: '/reports',
    title: '举报处理',
    iconComponent: ExclamationCircleOutlined,
    permissions: ['report.view']
  },
  {
    path: '/sensitive-words',
    title: '敏感词管理',
    iconComponent: WarningOutlined,
    permissions: ['system.view']
  },
  {
    path: '/video-tags',
    title: '视频标签管理',
    iconComponent: VideoCameraOutlined,
    permissions: ['video.view']
  },
  {
    path: '/user-rate-limits',
    title: '用户管理',
    iconComponent: ThunderboltOutlined,
    permissions: ['system.view']
  },
  {
    path: '/coupons',
    title: '优惠券管理',
    iconComponent: GiftOutlined,
    permissions: ['system.view']
  }
]

// 过滤可见菜单项
const visibleMenuItems = computed(() => {
  console.log('🔍 权限检查详情:', {
    isSuperAdmin: authStore.isSuperAdmin,
    isSuperAdminRaw: authStore.user?.isSuperAdmin,
    isSuperAdminType: typeof authStore.user?.isSuperAdmin,
    user: authStore.user,
    permissions: authStore.userPermissions,
    roles: authStore.userRoles,
    isAuthenticated: authStore.isAuthenticated,
    totalMenuItems: menuItems.length
  })

  const filtered = menuItems.filter(item => {
    // 超级管理员显示所有菜单
    if (authStore.isSuperAdmin) {
      console.log(`👑 菜单项 ${item.title}: 超级管理员，显示`)
      return true
    }

    // 检查权限
    const hasPermission = authStore.hasAnyPermission(item.permissions)
    console.log(`🔐 菜单项 ${item.title}: 检查权限 ${item.permissions}, 结果: ${hasPermission}, 用户权限:`, authStore.userPermissions)
    return hasPermission
  })

  // 如果没有菜单项显示，记录警告
  if (filtered.length === 0 && authStore.isAuthenticated) {
    console.warn('⚠️ 没有菜单项可见！请检查用户权限配置', {
      isAuthenticated: authStore.isAuthenticated,
      isSuperAdmin: authStore.isSuperAdmin,
      permissions: authStore.userPermissions,
      roles: authStore.userRoles
    })
  }

  // 显示调试信息
  if (authStore.isAuthenticated) {
    console.log('✅ 用户已登录，菜单项统计:', {
      总数: menuItems.length,
      显示: filtered.length,
      隐藏: menuItems.length - filtered.length,
      显示菜单: filtered.map(item => item.title),
      隐藏菜单: menuItems.filter(item => !filtered.includes(item)).map(item => item.title)
    })
  }

  console.log(`📋 可见菜单项: ${filtered.length}/${menuItems.length}`, filtered.map(item => item.title))
  return filtered
})

// 菜单选择处理
const handleMenuSelect = ({ key }: { key: string }) => {
  selectedKeys.value = [key]
  router.push(key)
}

// 监听路由变化
onMounted(() => {
  selectedKeys.value = [route.path]
})
</script>

<style scoped>
.sidebar-container {
  position: relative;
  height: 100%;
  width: 100%;
  background: linear-gradient(180deg, #ffffff 0%, #fafafa 100%);
  border-right: 1px solid #e5e7eb;
  display: flex;
  flex-direction: column;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  box-shadow:
    2px 0 8px rgba(0, 0, 0, 0.08),
    0 0 0 1px rgba(255, 255, 255, 0.05);
  backdrop-filter: blur(10px);
}

/* 侧边栏头部 */
.sidebar-header {
  padding: 1rem;
  border-bottom: 1px solid #e5e7eb;
  min-height: 64px;
}

.logo-section {
  display: flex;
  align-items: center;
  gap: 0.75rem;
}

.collapse-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: none;
  background: rgba(255, 255, 255, 0.8);
  border-radius: 6px;
  color: #6b7280;
  cursor: pointer;
  transition: all 0.3s ease;
  backdrop-filter: blur(4px);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}

.collapse-btn:hover {
  background: rgba(255, 255, 255, 0.9);
  color: #374151;
  transform: scale(1.05);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.15);
}

.logo-icon {
  width: 32px;
  height: 32px;
  color: #ff0050;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.3s ease;
}

.logo-icon:hover {
  transform: scale(1.1);
  filter: drop-shadow(0 0 8px rgba(255, 77, 109, 0.4));
}

.logo-text {
  font-size: 1.125rem;
  font-weight: 600;
  color: #111827;
  background: linear-gradient(135deg, #ff0050 0%, #ff4081 100%);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}

/* 菜单导航 */
.sidebar-nav {
  flex: 1;
  padding: 1rem 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: #cbd5e1 #f1f5f9;
}

.sidebar-nav::-webkit-scrollbar {
  width: 4px;
}

.sidebar-nav::-webkit-scrollbar-track {
  background: #f1f5f9;
  border-radius: 2px;
}

.sidebar-nav::-webkit-scrollbar-thumb {
  background: #cbd5e1;
  border-radius: 2px;
}

.sidebar-nav::-webkit-scrollbar-thumb:hover {
  background: #94a3b8;
}

.menu-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.menu-item {
  margin-bottom: 0.25rem;
}

.menu-link {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  padding: 0.75rem 1rem;
  color: #6b7280;
  text-decoration: none;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  border-radius: 0.5rem;
  margin: 0 0.5rem;
  position: relative;
  overflow: hidden;
  border: 1px solid transparent;
}

.menu-link::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  width: 100%;
  height: 100%;
  background: linear-gradient(135deg, rgba(255, 77, 109, 0.08), rgba(0, 255, 153, 0.08));
  opacity: 0;
  transition: opacity 0.3s ease;
  border-radius: inherit;
}

.menu-link:hover {
  color: #374151;
  transform: translateX(4px);
  border-color: rgba(255, 77, 109, 0.2);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.1);
}

.menu-link:hover::before {
  opacity: 1;
}

.menu-link-active {
  background: linear-gradient(135deg, #fef2f2 0%, #fef7f7 100%);
  color: #ff0050;
  font-weight: 600;
  border-color: rgba(255, 77, 109, 0.3);
  box-shadow: 0 2px 8px rgba(255, 77, 109, 0.15);
  position: relative;
}

.menu-link-active::after {
  content: '';
  position: absolute;
  bottom: 0;
  left: 0;
  width: 100%;
  height: 3px;
  background: linear-gradient(90deg, #ff0050, #ff4081);
  border-radius: 2px;
  box-shadow: 0 0 6px rgba(255, 77, 109, 0.4);
}

.menu-link-active:hover {
  transform: translateX(4px);
  box-shadow: 0 4px 16px rgba(255, 77, 109, 0.25);
}

.menu-icon {
  width: 20px;
  height: 20px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  position: relative;
  z-index: 1;
}

.menu-link:hover .menu-icon {
  transform: scale(1.1);
  filter: drop-shadow(0 0 4px rgba(255, 77, 109, 0.3));
}

.menu-link-active .menu-icon {
  transform: scale(1.1);
  filter: drop-shadow(0 0 4px rgba(255, 77, 109, 0.6));
}

.menu-text {
  font-size: 0.875rem;
  font-weight: 500;
  white-space: nowrap;
  position: relative;
  z-index: 1;
}

/* 侧边栏底部 */
.sidebar-footer {
  padding: 1rem;
  border-top: 1px solid rgba(229, 231, 235, 0.8);
  background: linear-gradient(180deg, rgba(249, 250, 251, 0.8) 0%, rgba(243, 244, 246, 0.8) 100%);
  backdrop-filter: blur(4px);
}

.user-info {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  padding: 0.75rem;
  border-radius: 0.5rem;
  background: rgba(255, 255, 255, 0.6);
  backdrop-filter: blur(4px);
  border: 1px solid rgba(229, 231, 235, 0.5);
  transition: all 0.3s ease;
}

.user-info:hover {
  background: rgba(255, 255, 255, 0.8);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
}

.user-avatar {
  width: 40px;
  height: 40px;
  background: linear-gradient(135deg, #ff0050 0%, #ff4081 100%);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: white;
  flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(255, 77, 109, 0.3);
  position: relative;
  transition: all 0.3s ease;
}

.user-avatar:hover {
  transform: scale(1.05);
  box-shadow: 0 4px 12px rgba(255, 77, 109, 0.4);
}

.user-avatar::after {
  content: '';
  position: absolute;
  inset: -2px;
  border-radius: 50%;
  background: linear-gradient(135deg, rgba(255, 77, 109, 0.3), rgba(255, 64, 129, 0.3));
  z-index: -1;
  opacity: 0;
  transition: opacity 0.3s ease;
}

.user-info:hover .user-avatar::after {
  opacity: 1;
}

.user-details {
  min-width: 0;
  flex: 1;
}

.user-name {
  font-size: 0.875rem;
  font-weight: 600;
  color: #111827;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-bottom: 0.125rem;
}

.user-role {
  font-size: 0.75rem;
  color: #6b7280;
  background: rgba(107, 114, 128, 0.1);
  padding: 0.125rem 0.375rem;
  border-radius: 0.25rem;
  font-weight: 500;
  display: inline-block;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .sidebar-container {
    width: 280px;
    box-shadow: 2px 0 16px rgba(0, 0, 0, 0.15);
  }

  .sidebar-header {
    padding: 0.75rem;
  }

  .sidebar-nav {
    padding: 0.75rem 0;
  }

  .sidebar-footer {
    padding: 0.75rem;
  }

  .menu-link {
    padding: 0.625rem 0.75rem;
    margin: 0 0.25rem;
  }

  .menu-link-active::after {
    width: 100%;
    height: 3px;
  }
}

/* 动画增强 */
.menu-link {
  animation: fadeInUp 0.6s ease-out forwards;
  opacity: 0;
}

.menu-item:nth-child(1) .menu-link { animation-delay: 0.1s; }
.menu-item:nth-child(2) .menu-link { animation-delay: 0.15s; }
.menu-item:nth-child(3) .menu-link { animation-delay: 0.2s; }
.menu-item:nth-child(4) .menu-link { animation-delay: 0.25s; }
.menu-item:nth-child(5) .menu-link { animation-delay: 0.3s; }
.menu-item:nth-child(6) .menu-link { animation-delay: 0.35s; }

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(20px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* 悬停时的微妙动画 */
.menu-link::after {
  content: '';
  position: absolute;
  bottom: 0;
  left: 50%;
  width: 0;
  height: 2px;
  background: linear-gradient(90deg, #ff0050, #ff4081);
  transition: all 0.3s ease;
  transform: translateX(-50%);
}

.menu-link:hover::after {
  width: 80%;
}

.menu-link-active::after {
  width: 100%;
  height: 3px;
}

/* 高对比度模式支持 */
@media (prefers-contrast: high) {
  .sidebar-container {
    border-right: 2px solid #000;
  }

  .sidebar-header {
    border-bottom: 2px solid #000;
  }

  .menu-link-active {
    border-color: #000;
  }
}

/* 减少动画模式支持 */
@media (prefers-reduced-motion: reduce) {
  .menu-link,
  .menu-icon,
  .user-avatar,
  .user-info,
  .logo-icon {
    animation: none !important;
    transition: none !important;
  }

  .menu-link::before,
  .menu-link::after,
  .user-avatar::after {
    transition: none !important;
  }
}
</style>