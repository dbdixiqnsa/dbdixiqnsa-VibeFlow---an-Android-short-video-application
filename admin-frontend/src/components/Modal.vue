<template>
  <Teleport to="body">
    <transition name="modal">
      <div v-if="visible" class="modal-overlay" @click="handleOverlayClick">
        <div class="modal-container" :style="containerStyle" @click.stop>
          <div class="modal-header">
            <h2 class="modal-title">{{ title }}</h2>
            <button
              v-if="closable"
              type="button"
              class="modal-close-btn"
              @click="handleCancel"
              aria-label="关闭对话框"
            >
              ×
            </button>
          </div>

          <div class="modal-body">
            <slot></slot>
          </div>

          <div v-if="showFooter" class="modal-footer">
            <button
              type="button"
              class="btn btn-secondary"
              @click="handleCancel"
              :disabled="cancelLoading"
            >
              {{ cancelText }}
            </button>
            <button
              type="button"
              class="btn btn-primary"
              @click="handleOk"
              :disabled="okLoading"
            >
              <span v-if="okLoading" class="loading-spinner"></span>
              {{ okText }}
            </button>
          </div>
        </div>
      </div>
    </transition>
  </Teleport>
</template>

<script setup lang="ts">
import { watch, onMounted, onUnmounted, computed } from 'vue'

interface Props {
  visible: boolean
  title: string
  okText?: string
  cancelText?: string
  closable?: boolean
  maskClosable?: boolean
  okLoading?: boolean
  cancelLoading?: boolean
  width?: string | number
  height?: string | number
  showFooter?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  okText: '确定',
  cancelText: '取消',
  closable: true,
  maskClosable: true,
  okLoading: false,
  cancelLoading: false,
  showFooter: true,
  width: '80%'
})

const emit = defineEmits<{
  'update:visible': [visible: boolean]
  ok: []
  cancel: []
}>()

// 处理确认
const handleOk = () => {
  emit('ok')
}

// 处理取消
const handleCancel = () => {
  emit('update:visible', false)
  emit('cancel')
}

// 处理遮罩点击
const handleOverlayClick = () => {
  if (props.maskClosable) {
    handleCancel()
  }
}

// 键盘事件处理
const handleKeydown = (event: KeyboardEvent) => {
  if (event.key === 'Escape' && props.visible && props.closable) {
    handleCancel()
  }
}

// 监听 visible 变化
watch(() => props.visible, (newVisible) => {
  if (newVisible) {
    // 模态框打开时，防止背景滚动
    document.body.style.overflow = 'hidden'
  } else {
    // 模态框关闭时，恢复背景滚动
    document.body.style.overflow = ''
  }
})

// 生命周期
onMounted(() => {
  document.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  document.removeEventListener('keydown', handleKeydown)
  document.body.style.overflow = ''
})

// 计算容器样式，支持宽度和高度
const containerStyle = computed(() => {
  const w = props.width
  const h = props.height

  let maxWidth = ''
  if (typeof w === 'number') {
    maxWidth = `${w}px`
  } else if (typeof w === 'string') {
    maxWidth = w
  } else {
    maxWidth = '80%'
  }

  let maxHeight = ''
  if (typeof h === 'number') {
    maxHeight = `${h}px`
  } else if (typeof h === 'string') {
    maxHeight = h
  } else {
    maxHeight = '90vh' // 默认最大高度
  }

  return {
    maxWidth,
    width: '100%',
    maxHeight,
    height: 'auto'
  }
})
</script>

<style scoped>
.modal-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
  padding: 20px;
}

.modal-container {
  background: white;
  border-radius: 8px;
  box-shadow: 0 4px 6px rgba(0, 0, 0, 0.1);
  max-width: 500px;
  width: 100%;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  color: #111827; /* 默认正文为深色，覆盖继承的浅色文本 */
}

.modal-header {
  padding: 20px 24px 16px;
  border-bottom: 1px solid #e9ecef;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.modal-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #495057;
}

.modal-close-btn {
  background: none;
  border: none;
  font-size: 24px;
  color: #6c757d;
  cursor: pointer;
  padding: 0;
  width: 24px;
  height: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 4px;
  transition: all 0.2s ease;
}

.modal-close-btn:hover {
  background: #f8f9fa;
  color: #495057;
}

.modal-body {
  padding: 16px 24px;
  flex: 1;
  overflow-y: auto;
}

.modal-footer {
  padding: 16px 24px 20px;
  border-top: 1px solid #e9ecef;
  display: flex;
  gap: 12px;
  justify-content: flex-end;
}

.btn {
  padding: 8px 16px;
  border: 1px solid transparent;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.btn:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.btn-primary {
  background: #007bff;
  color: white;
  border-color: #007bff;
}

.btn-primary:hover:not(:disabled) {
  background: #0056b3;
  border-color: #004085;
}

.btn-secondary {
  background: #6c757d;
  color: white;
  border-color: #6c757d;
}

.btn-secondary:hover:not(:disabled) {
  background: #545b62;
  border-color: #4e555b;
}

.loading-spinner {
  width: 14px;
  height: 14px;
  border: 2px solid transparent;
  border-top: 2px solid currentColor;
  border-radius: 50%;
  animation: spin 1s linear infinite;
}

@keyframes spin {
  0% { transform: rotate(0deg); }
  100% { transform: rotate(360deg); }
}

/* 过渡动画 */
.modal-enter-active,
.modal-leave-active {
  transition: opacity 0.3s ease;
}

.modal-enter-from,
.modal-leave-to {
  opacity: 0;
}

.modal-enter-active .modal-container,
.modal-leave-active .modal-container {
  transition: transform 0.3s ease;
}

.modal-enter-from .modal-container,
.modal-leave-to .modal-container {
  transform: scale(0.9) translateY(-20px);
}

/* 响应式设计 */
@media (max-width: 576px) {
  .modal-overlay {
    padding: 10px;
  }

  .modal-container {
    max-width: none;
    max-height: 95vh;
  }

  .modal-header,
  .modal-body,
  .modal-footer {
    padding-left: 16px;
    padding-right: 16px;
  }

  .modal-footer {
    flex-direction: column-reverse;
  }

  .btn {
    width: 100%;
    justify-content: center;
  }
}
</style>