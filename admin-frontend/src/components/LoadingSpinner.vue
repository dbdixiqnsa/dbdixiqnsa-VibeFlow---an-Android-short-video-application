<template>
  <div class="loading-spinner" :class="{ 'loading-spinner--small': size === 'small' }">
    <div class="spinner-ring"></div>
    <div class="spinner-ring"></div>
    <div class="spinner-ring"></div>
    <div class="spinner-ring"></div>
  </div>
</template>

<script setup lang="ts">
interface Props {
  size?: 'small' | 'medium' | 'large'
}

withDefaults(defineProps<Props>(), {
  size: 'medium'
})
</script>

<style scoped>
.loading-spinner {
  display: inline-block;
  position: relative;
  width: 40px;
  height: 40px;
}

.loading-spinner--small {
  width: 24px;
  height: 24px;
}

.spinner-ring {
  box-sizing: border-box;
  display: block;
  position: absolute;
  width: 32px;
  height: 32px;
  margin: 4px;
  border: 3px solid #ff0050;
  border-radius: 50%;
  animation: spinner-ring 1.2s cubic-bezier(0.5, 0, 0.5, 1) infinite;
  border-color: #ff0050 transparent transparent transparent;
}

.loading-spinner--small .spinner-ring {
  width: 16px;
  height: 16px;
  margin: 4px;
  border-width: 2px;
}

.spinner-ring:nth-child(1) {
  animation-delay: -0.45s;
}

.spinner-ring:nth-child(2) {
  animation-delay: -0.3s;
}

.spinner-ring:nth-child(3) {
  animation-delay: -0.15s;
}

.spinner-ring:nth-child(4) {
  animation-delay: 0s;
}

@keyframes spinner-ring {
  0% {
    transform: rotate(0deg);
  }
  100% {
    transform: rotate(360deg);
  }
}

/* 减少动画模式支持 */
@media (prefers-reduced-motion: reduce) {
  .spinner-ring {
    animation: none;
  }

  .loading-spinner {
    border: 2px solid #ff0050;
    border-top: 2px solid transparent;
    border-radius: 50%;
    animation: simple-spin 1s linear infinite;
  }

  @keyframes simple-spin {
    0% { transform: rotate(0deg); }
    100% { transform: rotate(360deg); }
  }
}
</style>