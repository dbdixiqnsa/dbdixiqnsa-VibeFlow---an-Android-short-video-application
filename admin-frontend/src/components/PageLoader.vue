<template>
  <div class="page-loader">
    <div class="loader-content">
      <LoadingSpinner size="large" />
      <div class="loader-text">
        <h3 class="loader-title">{{ title }}</h3>
        <p class="loader-subtitle">{{ subtitle }}</p>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import LoadingSpinner from './LoadingSpinner.vue'

interface Props {
  title?: string
  subtitle?: string
}

withDefaults(defineProps<Props>(), {
  title: '加载中',
  subtitle: '请稍候...'
})
</script>

<style scoped>
.page-loader {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 200px;
  padding: 2rem;
}

.loader-content {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 1rem;
  text-align: center;
}

.loader-text {
  margin-top: 0.5rem;
}

.loader-title {
  font-size: 1.125rem;
  font-weight: 600;
  color: #374151;
  margin: 0 0 0.25rem 0;
}

.loader-subtitle {
  font-size: 0.875rem;
  color: #6b7280;
  margin: 0;
}

/* 移动端优化 */
@media (max-width: 640px) {
  .page-loader {
    min-height: 150px;
    padding: 1.5rem;
  }

  .loader-content {
    gap: 0.75rem;
  }

  .loader-title {
    font-size: 1rem;
  }

  .loader-subtitle {
    font-size: 0.8125rem;
  }
}

/* 高对比度模式支持 */
@media (prefers-contrast: high) {
  .loader-title {
    color: #000;
  }

  .loader-subtitle {
    color: #000;
  }
}
</style>