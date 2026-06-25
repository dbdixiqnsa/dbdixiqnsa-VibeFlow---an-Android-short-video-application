<template>
  <div class="skeleton-container" :style="{ height: height }">
    <slot>
      <!-- 默认骨架屏 -->
      <div class="skeleton-default">
        <div class="skeleton-content">
          <div class="skeleton-title" :style="{ width: titleWidth }"></div>
          <div class="skeleton-rows">
            <div 
              v-for="n in rows" 
              :key="n" 
              class="skeleton-row"
              :style="{ width: n === rows ? lastRowWidth : '100%' }"
            ></div>
          </div>
        </div>
      </div>
    </slot>
  </div>
</template>

<script setup lang="ts">
defineProps({
  height: {
    type: String,
    default: '200px'
  },
  rows: {
    type: Number,
    default: 3
  },
  titleWidth: {
    type: String,
    default: '40%'
  },
  lastRowWidth: {
    type: String,
    default: '60%'
  },
  animated: {
    type: Boolean,
    default: true
  }
})
</script>

<style scoped>
.skeleton-container {
  width: 100%;
  overflow: hidden;
}

.skeleton-default {
  padding: 16px;
}

.skeleton-content {
  width: 100%;
}

.skeleton-title {
  height: 24px;
  background: linear-gradient(90deg, #f0f0f0 25%, #e0e0e0 50%, #f0f0f0 75%);
  background-size: 200% 100%;
  border-radius: 4px;
  margin-bottom: 16px;
  animation: shimmer 1.5s infinite;
}

.skeleton-rows {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.skeleton-row {
  height: 16px;
  background: linear-gradient(90deg, #f0f0f0 25%, #e8e8e8 50%, #f0f0f0 75%);
  background-size: 200% 100%;
  border-radius: 4px;
  animation: shimmer 1.5s infinite;
}

@keyframes shimmer {
  0% {
    background-position: 200% 0;
  }
  100% {
    background-position: -200% 0;
  }
}
</style>
