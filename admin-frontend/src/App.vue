<template>
  <div class="min-h-screen">
    <!-- 登录页面 - 保持原有样式 -->
    <div v-if="$route.path === '/login'" class="min-h-screen bg-gray-50">
      <router-view />
    </div>

    <!-- 后台管理页面 - 使用 Ant Design Layout -->
    <div v-else>
      <a-layout class="min-h-screen">
        <!-- 侧边栏 -->
        <a-layout-sider
          v-model:collapsed="sidebarCollapsed"
          :trigger="null"
          collapsible
          :width="240"
          :collapsed-width="80"
          class="bg-white border-r border-gray-200"
          theme="light"
        >
          <Sidebar ref="sidebarRef" :collapsed="sidebarCollapsed" @toggle="handleSidebarToggle" />
        </a-layout-sider>

        <!-- 主内容区域 -->
        <a-layout>
          <!-- 顶部导航栏 -->
          <a-layout-header class="bg-white border-b border-gray-200 px-6 min-h-[64px]">
            <div class="w-full header-grid">
              <!-- 左侧：面包屑导航（占满剩余空间，禁止换行） -->
              <div class="flex items-center h-full flex-1 min-w-0">
                <a-breadcrumb
                  v-if="breadcrumbItems.length > 0"
                  class="mb-0 h-full flex items-center whitespace-nowrap overflow-hidden"
                >
                  <a-breadcrumb-item
                    v-for="(item, index) in breadcrumbItems"
                    :key="index"
                  >
                    <router-link
                      v-if="item.path"
                      :to="item.path"
                      class="text-blue-600 hover:text-blue-800 inline-flex items-center h-full truncate"
                    >
                      {{ '/ ' + item.title }}
                    </router-link>
                    <span v-else class="truncate">{{ '/ ' + item.title }}</span>
                  </a-breadcrumb-item>
                </a-breadcrumb>
              </div>

              <!-- 右侧：用户信息（固定在右侧） -->
              <div class="header-right">
                <!-- 用户信息和操作 -->
                <a-dropdown v-model:open="dropdownOpen" :trigger="['click']" placement="bottomRight" :overlayStyle="{ zIndex: 1200 }">
                  <a-button type="text" class="flex items-center space-x-2 px-4 py-2 h-8">
                    <UserOutlined />
                    <span class="truncate font-medium">{{ authStore.displayName }}</span>
                    <DownOutlined :class="['arrow-icon', { 'arrow-rotated': dropdownOpen }]" />
                  </a-button>
                  <template #overlay>
                    <a-menu>
                      <a-menu-item key="logout" @click="handleLogout" class="text-red-600">
                        <LogoutOutlined />
                        退出登录
                      </a-menu-item>
                    </a-menu>
                  </template>
                </a-dropdown>
              </div>
            </div>
          </a-layout-header>

          <!-- 页面内容区域 -->
          <a-layout-content class="bg-gray-50 flex">
            <div class="p-0 flex-1">
              <!-- 页面内容 -->
              <router-view />
            </div>
          </a-layout-content>
        </a-layout>
      </a-layout>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from './stores/auth'
import Sidebar from './components/Sidebar.vue'
import {
  UserOutlined,
  DownOutlined,
  LogoutOutlined
} from '@ant-design/icons-vue'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
// 侧边栏状态
const sidebarCollapsed = ref(false)
// 下拉是否打开（用于箭头旋转）
const dropdownOpen = ref(false)

// 面包屑数据
const breadcrumbItems = computed(() => {
  const items: { title: string; path: string | null }[] = []
  const pathSegments = route.path.split('/').filter(Boolean)

  // 根路径或一级路径只显示当前页面标题（不显示“首页”）
  if (pathSegments.length === 0) {
    const rootRecord = router.getRoutes().find(r => r.path === '/')
    const title = rootRecord?.meta?.title || '首页'
    return [{ title: title, path: null }]
  }

  if (pathSegments.length === 1) {
    const singlePath = '/' + pathSegments[0]
    const routeRecord = router.getRoutes().find(r => r.path === singlePath)
    const title = routeRecord?.meta?.title || pathSegments[0]
    return [{ title: title, path: null }]
  }

  // 多级路径：按层级显示，但仍然不包含“首页”
  let currentPath = ''
  pathSegments.forEach((segment, index) => {
    currentPath += '/' + segment
    const routeRecord = router.getRoutes().find(r => r.path === currentPath)
    if (routeRecord?.meta?.title) {
      items.push({
        title: routeRecord.meta.title as string,
        path: index === pathSegments.length - 1 ? null : currentPath
      })
    }
  })

  return items
})

// 侧边栏切换
const handleSidebarToggle = () => {
  sidebarCollapsed.value = !sidebarCollapsed.value
}

// 登出处理
const handleLogout = () => {
  authStore.logout()
  router.push('/login')
}

onMounted(() => {
  authStore.initializeAuth()
  console.log('App初始化:', {
    isAuthenticated: authStore.isAuthenticated,
    isSuperAdmin: authStore.isSuperAdmin,
    permissions: authStore.userPermissions,
    displayName: authStore.displayName,
    currentRoute: route.path
  })
})
</script>

<style>
/* 全局样式 */
html, body {
  height: 100%;
  margin: 0;
  padding: 0;
}

/* Ant Design 自定义样式 */
.ant-layout {
  background: #f5f5f5;
  height: 100vh;
}

.ant-layout-sider {
  box-shadow: 2px 0 8px rgba(0, 0, 0, 0.05);
  height: 100vh;
  overflow: hidden;
}

.ant-layout-header {
  padding: 0 24px;
  background: #fff !important;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.05);
  flex-shrink: 0;
}

/* header grid 布局：左侧占满剩余空间，右侧自动宽度 */
.header-grid {
  display: grid;
  grid-template-columns: 1fr auto;
  align-items: center;
  gap: 12px;
}

.header-right {
  justify-self: end;
  display: flex;
  align-items: center;
}

/* 强制 header 固定高度并确保子元素充满高度用于垂直居中 */
.ant-layout-header {
  height: 64px;
  box-sizing: border-box;
}

.header-grid {
  height: 100%;
  align-items: center;
}

/* 按钮内元素垂直居中 */
.header-right .ant-btn {
  height: 40px;
  display: inline-flex;
  align-items: center;
  padding-top: 0;
  padding-bottom: 0;
}
.header-right .ant-btn > span,
.header-right .ant-btn svg {
  display: inline-flex;
  align-items: center;
}

.ant-layout-content {
  margin: 0;
  padding: 0;
  height: calc(100vh - 64px);
  overflow-y: auto;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .ant-layout-header {
    padding: 0 16px;
  }

  .ant-layout-content > div {
    padding: 16px;
  }
}

/* Header 中的 Ant Design 面包屑左偏移微调（覆盖） */
.ant-layout-header .ant-breadcrumb {
  margin-left: -28px;
}

@media (max-width: 640px) {
  .ant-layout-header .ant-breadcrumb {
    margin-left: -6px;
  }
}

/* 自定义滚动条 */
.ant-layout-sider .ant-menu {
  border-right: none;
}

.ant-layout-sider .ant-menu-item {
  margin: 4px 8px;
  border-radius: 6px;
}

.ant-layout-sider .ant-menu-item-selected {
  background: linear-gradient(135deg, #1890ff 0%, #40a9ff 100%);
  color: white;
}

.ant-layout-sider .ant-menu-item-selected::after {
  border-right: 3px solid #1890ff;
}

/* 搜索框样式 */
.ant-input-affix-wrapper {
  border-radius: 6px;
}

/* 下拉菜单样式 */
.ant-dropdown-menu {
  border-radius: 6px;
}

/* 用户信息按钮样式 */
.ant-layout-header .flex.items-center.justify-end {
  height: 100%;
  align-items: center;
}

.ant-layout-header .ant-btn {
  height: 32px !important;
  line-height: 30px !important;
}

/* 箭头图标过渡与旋转状态 */
.arrow-icon {
  transition: transform .18s ease;
  display: inline-flex;
  vertical-align: middle;
}
.arrow-rotated {
  transform: rotate(180deg);
}
</style>

