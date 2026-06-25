<template>
  <div class="error-message" :class="{ 'error-message--dismissible': dismissible }">
    <div class="error-content">
      <div class="error-icon">
        <svg fill="currentColor" viewBox="0 0 20 20">
          <path fill-rule="evenodd" d="M18 10a8 8 0 11-16 0 8 8 0 0116 0zm-7 4a1 1 0 11-2 0 1 1 0 012 0zm-1-9a1 1 0 00-1 1v4a1 1 0 102 0V6a1 1 0 00-1-1z" clip-rule="evenodd"/>
        </svg>
      </div>
      <div class="error-text">
        <h4 class="error-title">{{ title }}</h4>
        <p class="error-description">{{ message }}</p>
      </div>
      <button
        v-if="dismissible"
        @click="$emit('dismiss')"
        class="error-dismiss"
        aria-label="关闭错误提示"
      >
        <svg fill="currentColor" viewBox="0 0 20 20">
          <path fill-rule="evenodd" d="M4.293 4.293a1 1 0 011.414 0L10 8.586l4.293-4.293a1 1 0 111.414 1.414L11.414 10l4.293 4.293a1 1 0 01-1.414 1.414L10 11.414l-4.293 4.293a1 1 0 01-1.414-1.414L8.586 10 4.293 5.707a1 1 0 010-1.414z" clip-rule="evenodd"/>
        </svg>
      </button>
    </div>
    <div v-if="showRetry" class="error-actions">
      <button
        @click="$emit('retry')"
        class="error-retry-btn"
      >
        重试
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
interface Props {
  title?: string
  message: string
  dismissible?: boolean
  showRetry?: boolean
}

withDefaults(defineProps<Props>(), {
  title: '发生错误',
  dismissible: true,
  showRetry: false
})

defineEmits<{
  dismiss: []
  retry: []
}>()
</script>

<style scoped>
.error-message {
  background: linear-gradient(135deg, #fef2f2 0%, #fef7f7 100%);
  border: 1px solid #fecaca;
  border-radius: 0.5rem;
  padding: 1rem;
  margin-bottom: 1rem;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}

.error-message--dismissible {
  position: relative;
}

.error-content {
  display: flex;
  align-items: flex-start;
  gap: 0.75rem;
}

.error-icon {
  flex-shrink: 0;
  width: 1.25rem;
  height: 1.25rem;
  color: #dc2626;
  margin-top: 0.125rem;
}

.error-text {
  flex: 1;
  min-width: 0;
}

.error-title {
  font-size: 0.875rem;
  font-weight: 600;
  color: #dc2626;
  margin: 0 0 0.25rem 0;
}

.error-description {
  font-size: 0.875rem;
  color: #7f1d1d;
  margin: 0;
  line-height: 1.5;
}

.error-dismiss {
  flex-shrink: 0;
  width: 1.25rem;
  height: 1.25rem;
  color: #dc2626;
  background: none;
  border: none;
  cursor: pointer;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 0.25rem;
  transition: all 0.2s ease;
}

.error-dismiss:hover {
  background-color: rgba(220, 38, 38, 0.1);
  color: #b91c1c;
}

.error-actions {
  margin-top: 0.75rem;
  padding-top: 0.75rem;
  border-top: 1px solid #fecaca;
  display: flex;
  justify-content: flex-end;
}

.error-retry-btn {
  background: #dc2626;
  color: white;
  border: none;
  padding: 0.375rem 0.75rem;
  border-radius: 0.375rem;
  font-size: 0.875rem;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
}

.error-retry-btn:hover {
  background: #b91c1c;
  transform: translateY(-1px);
  box-shadow: 0 2px 4px rgba(220, 38, 38, 0.2);
}

.error-retry-btn:active {
  transform: translateY(0);
}

/* 动画效果 */
.error-message {
  animation: errorSlideIn 0.3s ease-out;
}

@keyframes errorSlideIn {
  from {
    opacity: 0;
    transform: translateY(-10px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* 移动端优化 */
@media (max-width: 640px) {
  .error-message {
    padding: 0.75rem;
  }

  .error-content {
    gap: 0.5rem;
  }

  .error-icon {
    width: 1rem;
    height: 1rem;
  }

  .error-title {
    font-size: 0.8125rem;
  }

  .error-description {
    font-size: 0.8125rem;
  }

  .error-dismiss {
    width: 1rem;
    height: 1rem;
  }
}

/* 高对比度模式支持 */
@media (prefers-contrast: high) {
  .error-message {
    border: 2px solid #000;
    background: #fff;
  }

  .error-title {
    color: #000;
  }

  .error-description {
    color: #000;
  }
}

/* 减少动画模式支持 */
@media (prefers-reduced-motion: reduce) {
  .error-message {
    animation: none;
  }

  .error-retry-btn {
    transition: none;
  }

  .error-dismiss {
    transition: none;
  }
}
</style>