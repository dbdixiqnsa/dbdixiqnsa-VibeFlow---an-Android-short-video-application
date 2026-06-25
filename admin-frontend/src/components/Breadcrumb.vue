<template>
  <nav aria-label="面包屑导航" class="breadcrumb-nav">
    <ol class="breadcrumb-list">
      <li class="breadcrumb-item">
        <router-link to="/" class="breadcrumb-link">
          <svg class="breadcrumb-icon" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M3 7v10a2 2 0 002 2h14a2 2 0 002-2V9a2 2 0 00-2-2H5a2 2 0 00-2-2z"/>
            <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8 5a2 2 0 012-2h4a2 2 0 012 2v4H8V5z"/>
          </svg>
          首页
        </router-link>
      </li>

      <li v-for="(crumb, index) in breadcrumbs" :key="crumb.path" class="breadcrumb-item">
        <svg class="breadcrumb-separator" fill="currentColor" viewBox="0 0 20 20">
          <path fill-rule="evenodd" d="M7.293 14.707a1 1 0 010-1.414L10.586 10 7.293 6.707a1 1 0 011.414-1.414l4 4a1 1 0 010 1.414l-4 4a1 1 0 01-1.414 0z" clip-rule="evenodd"/>
        </svg>

        <span v-if="index === breadcrumbs.length - 1" class="breadcrumb-current">
          {{ crumb.title }}
        </span>

        <router-link
          v-else
          :to="crumb.path"
          class="breadcrumb-link"
        >
          {{ crumb.title }}
        </router-link>
      </li>
    </ol>
  </nav>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

interface BreadcrumbItem {
  title: string
  path: string
}

const breadcrumbs = computed(() => {
  const crumbs: BreadcrumbItem[] = []
  const pathSegments = route.path.split('/').filter(Boolean)

  let currentPath = ''

  for (const segment of pathSegments) {
    currentPath += '/' + segment

    // 根据路径生成标题
    let title = ''
    switch (segment) {
      case 'shop-applications':
        title = '商家申请审核'
        break
      case 'products':
        title = '商品管理'
        break
      case 'videos':
        title = '视频审核'
        break
      case 'reports':
        title = '举报处理'
        break
      default:
        title = segment.charAt(0).toUpperCase() + segment.slice(1)
    }

    crumbs.push({
      title,
      path: currentPath
    })
  }

  return crumbs
})
</script>

<style scoped>
.breadcrumb-nav {
  margin-bottom: 1.5rem;
  /* 向左微调，靠近页面左边缘 */
  margin-left: -12px;
}

.breadcrumb-list {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.5rem;
  list-style: none;
  margin: 0;
  padding: 0;
}

.breadcrumb-item {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.breadcrumb-link {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  color: #6b7280;
  text-decoration: none;
  font-size: 0.875rem;
  font-weight: 500;
  padding: 0.25rem 0.5rem;
  border-radius: 0.375rem;
  transition: all 0.2s ease;
}

.breadcrumb-link:hover {
  color: #374151;
  background-color: #f3f4f6;
}

.breadcrumb-link:focus {
  outline: 2px solid #3b82f6;
  outline-offset: 2px;
}

.breadcrumb-icon {
  width: 1rem;
  height: 1rem;
}

.breadcrumb-separator {
  width: 1rem;
  height: 1rem;
  color: #d1d5db;
  flex-shrink: 0;
}

.breadcrumb-current {
  color: #374151;
  font-size: 0.875rem;
  font-weight: 600;
  padding: 0.25rem 0.5rem;
  background-color: #f3f4f6;
  border-radius: 0.375rem;
}

/* 移动端响应式 */
@media (max-width: 640px) {
  .breadcrumb-nav {
    margin-bottom: 1rem;
    margin-left: -6px;
  }

  .breadcrumb-list {
    gap: 0.25rem;
  }

  .breadcrumb-link,
  .breadcrumb-current {
    font-size: 0.75rem;
    padding: 0.125rem 0.375rem;
  }

  .breadcrumb-icon {
    width: 0.875rem;
    height: 0.875rem;
  }

  .breadcrumb-separator {
    width: 0.875rem;
    height: 0.875rem;
  }
}

/* 长路径截断 */
@media (max-width: 768px) {
  .breadcrumb-list {
    max-width: 100%;
  }

  .breadcrumb-item:not(:first-child):not(:nth-child(2)) {
    display: none;
  }

  .breadcrumb-item:nth-child(2)::after {
    content: '...';
    color: #9ca3af;
    font-size: 0.875rem;
    margin-left: 0.25rem;
  }
}

/* 高对比度模式支持 */
@media (prefers-contrast: high) {
  .breadcrumb-link {
    border: 1px solid #000;
  }

  .breadcrumb-current {
    border: 1px solid #000;
    background-color: #fff;
  }

  .breadcrumb-separator {
    color: #000;
  }
}
</style>