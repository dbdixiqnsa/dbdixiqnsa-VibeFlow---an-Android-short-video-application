<template>
  <div class="min-h-screen flex items-center justify-center bg-[#0b0b0b] px-4 sm:px-6 lg:px-8">
    <!-- 背景装饰 -->
    <div class="absolute inset-0 overflow-hidden">
      <div class="absolute -top-40 -right-40 w-80 h-80 bg-gradient-to-br from-green-200/20 to-emerald-300/20 rounded-full blur-3xl"></div>
      <div class="absolute -bottom-40 -left-40 w-80 h-80 bg-gradient-to-tr from-orange-200/20 to-yellow-300/20 rounded-full blur-3xl"></div>
    </div>

    <div class="neon-wrapper relative flex items-center justify-center" :class="{ 'register-mode': isRegister }">
      <!-- 霓虹多条 SVG 发光线条（装饰） -->
      <svg class="neon-svg" viewBox="0 0 560 560" aria-hidden="true" role="img" preserveAspectRatio="xMidYMid meet">
        <defs>
          <!-- 发光滤镜 -->
          <filter id="glow" x="-50%" y="-50%" width="200%" height="200%">
            <feGaussianBlur stdDeviation="6" result="coloredBlur"/>
            <feMerge>
              <feMergeNode in="coloredBlur"/>
              <feMergeNode in="SourceGraphic"/>
            </feMerge>
          </filter>
        </defs>
        <g class="neon-paths" transform="translate(0,0)">
          <!-- 三条略有不同的手绘式闭合路径，形成多条发光线条 -->
          <path class="neon-path p1" d="M280,60 C360,60 460,160 460,240 C460,320 360,420 280,420 C200,420 100,320 100,240 C100,160 200,60 280,60 Z"/>
          <path class="neon-path p2" d="M280,40 C370,70 470,170 450,240 C430,310 330,430 250,420 C170,410 90,320 120,240 C150,160 190,30 280,40 Z"/>
          <path class="neon-path p3" d="M280,80 C360,70 480,180 470,260 C460,340 340,430 260,400 C180,370 90,320 110,240 C130,160 200,80 280,80 Z"/>
        </g>
      </svg>

      <!-- 登录/注册卡片 -->
      <div class="bg-black/60 backdrop-blur-sm rounded-3xl shadow-xl border border-white/10 overflow-hidden card form-container">
        <!-- 头部区域 -->
        <div class="px-8 pt-6 pb-6" style="text-align: center;">
          <h1 class="text-3xl font-extrabold text-white tracking-tight mb-4 title-transition" :class="{ 'register-title': isRegister }">
            {{ isRegister ? '注册' : '登录' }}
          </h1>
        </div>

        <!-- 表单区域 -->
        <div class="px-8 pb-8">
          <form @submit.prevent="handleSubmit" class="space-y-6 form-content">
            <!-- 表单区域 -->
            <div class="form-fields">
              <!-- 用户名/邮箱输入框 -->
              <div class="field-group">
                <label for="username" class="field-label text-white text-sm font-medium">
                  {{ isRegister ? '用户名' : '账号' }}
                </label>
                <input
                  id="username"
                  name="username"
                  type="text"
                  required
                  class="neon-input flex-1"
                  :placeholder="isRegister ? '请输入用户名' : '请输入用户名或邮箱'"
                  v-model="username"
                />
              </div>

              <!-- 密码输入框 -->
              <div class="field-group">
                <label for="password" class="field-label text-white text-sm font-medium">密码</label>
                <div class="input-container">
                  <input
                    id="password"
                    name="password"
                    :type="showPassword ? 'text' : 'password'"
                    required
                    class="neon-input password-input"
                    placeholder="请输入密码"
                    v-model="password"
                  />
                  <button
                    type="button"
                    class="password-toggle-btn"
                    @click="showPassword = !showPassword"
                    :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                  >
                    <svg class="password-icon" :class="{ 'visible': showPassword }" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                      <path d="M1 12C1 12 5 4 12 4C19 4 23 12 23 12C23 12 19 20 12 20C5 20 1 12 1 12Z" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
                      <circle cx="12" cy="12" r="3" stroke="currentColor" stroke-width="2"/>
                      <path v-if="!showPassword" d="M2 2L22 22" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
                    </svg>
                  </button>
                </div>
              </div>

              <!-- 确认密码输入框（仅注册时显示） -->
              <div v-if="isRegister" class="field-group confirm-password-transition" :class="{ 'visible': isRegister }">
                <label for="confirmPassword" class="field-label text-white text-sm font-medium">确认密码</label>
                <div class="input-container">
                  <input
                    id="confirmPassword"
                    name="confirmPassword"
                    :type="showConfirmPassword ? 'text' : 'password'"
                    required
                    class="neon-input password-input"
                    placeholder="请再次输入密码"
                    v-model="confirmPassword"
                  />
                  <button
                    type="button"
                    class="password-toggle-btn"
                    @click="showConfirmPassword = !showConfirmPassword"
                    :aria-label="showConfirmPassword ? '隐藏密码' : '显示密码'"
                  >
                    <svg class="password-icon" :class="{ 'visible': showConfirmPassword }" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                      <path d="M1 12C1 12 5 4 12 4C19 4 23 12 23 12C23 12 19 20 12 20C5 20 1 12 1 12Z" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
                      <circle cx="12" cy="12" r="3" stroke="currentColor" stroke-width="2"/>
                      <path v-if="!showConfirmPassword" d="M2 2L22 22" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
                    </svg>
                  </button>
                </div>
              </div>

              <!-- 新版滑块验证（仅注册时显示） -->
              <div v-if="isRegister" class="field-group slider-field-transition" :class="{ 'visible': isRegister }">
                <div class="modern-slider-container">
                  <div
                    ref="modernSliderTrack"
                    class="modern-slider-track"
                    :class="{ 'completed': sliderCompleted }"
                    @click="handleModernSliderClick"
                  >
                    <!-- 进度条 -->
                    <div
                      class="slider-progress"
                      :style="{ width: sliderProgress + '%' }"
                    ></div>

                    <!-- 滑块 -->
                    <div
                      class="modern-slider-thumb"
                      :class="{ 'completed': sliderCompleted, 'dragging': isSliderDragging }"
                      :style="{ left: sliderThumbLeft }"
                      @mousedown="handleModernSliderStart"
                      @touchstart="handleModernSliderStart"
                    >
                      <div class="thumb-icon">
                        <span v-if="!sliderCompleted">→</span>
                        <span v-else>✓</span>
                      </div>
                      <div class="thumb-glow"></div>
                    </div>

                    <!-- 提示文字 -->
                    <div class="slider-text">
                      <span v-if="!sliderCompleted">请拖动滑块完成验证</span>
                      <span v-else class="success-text">验证成功</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <!-- 统一提示样式 -->
            <div v-if="errorVisible" :class="['success-notification error-notification', { 'fade-out': !error }]">
              <div class="error-icon">✕</div>
              <span class="success-text">{{ error }}</span>
              <div class="success-glow"></div>
            </div>

            <!-- 成功提示（浮动在页面顶部） -->
            <div v-if="successVisible" :class="['success-notification', { 'fade-out': !success }]">
              <div class="success-icon">✓</div>
              <span class="success-text">{{ success }}</span>
              <div class="success-glow"></div>
            </div>

            <!-- 登录/注册按钮 -->
            <button
              type="submit"
              :disabled="loading || (isRegister && !sliderCompleted)"
              class="neon-button"
              style="margin: 0 auto; display: block;"
            >
              <span class="text-lg md:text-xl">{{ loading ? (isRegister ? '注册中...' : '登录中...') : (isRegister ? '注册' : '登录') }}</span>
            </button>

            <!-- 链接行 -->
            <div class="flex justify-center mt-8">
              <div class="text-sm text-gray-300" style="position: fixed; left: 50%; transform: translateX(-50%); margin-top: 2rem;">
                <a v-if="!isRegister" href="#" class="link-neon hover:underline">忘记密码</a>
                <span v-if="!isRegister" style="display: inline-block; width: 3rem;"></span>
                <a v-if="!isRegister" href="javascript:void(0)" @click="toggleMode" class="link-neon hover:underline">
                  注册
                </a>
                <!-- 返回登录按钮（注册模式下水平居中显示） -->
                <a v-if="isRegister" href="javascript:void(0)" @click="toggleMode" class="link-neon hover:underline">
                  返回登录
                </a>
              </div>
            </div>
          </form>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { login, register } from '../api/auth'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

const username = ref('')
const password = ref('')
const confirmPassword = ref('')
const loading = ref(false)
const error = ref('')
const errorVisible = ref(false)
const success = ref('')
const successVisible = ref(false)
const isRegister = ref(false)

// 密码显示控制
const showPassword = ref(false)
const showConfirmPassword = ref(false)

// 新版滑块验证相关状态
const sliderCompleted = ref(false)
const sliderProgress = ref(0)
const modernSliderTrack = ref<HTMLElement | null>(null)
const isSliderDragging = ref(false)
const sliderStartX = ref(0)
const sliderInitialProgress = ref(0)
let animationFrame: number | null = null

// 显示权限不足提示（复用逻辑抽取为函数）
const showNoPermissionHint = (required: string | undefined) => {
  const permNames = required ? required.split(',').map(p => {
    const map: Record<string, string> = {
      'system.view': '系统查看',
      'merchant.view': '商家管理',
      'video.view': '视频管理',
      'report.view': '举报管理'
    }
    return map[p] || p
  }).join('、') : '相关权限'
  error.value = `权限不足，无法访问该页面（需要: ${permNames}）。当前账号非管理员，请使用管理员账号登录。`
  errorVisible.value = true

  // 清理 URL query 参数，避免刷新后重复提示
  router.replace({ path: '/login' })

  setTimeout(() => {
    error.value = ''
    setTimeout(() => { errorVisible.value = false }, 500)
  }, 5000)
}

// 监听路由 query 变化，处理从其他页面重定向过来的情况
watch(() => route.query.reason, (newReason) => {
  if (newReason === 'no_permission') {
    showNoPermissionHint(route.query.required as string | undefined)
  }
}, { immediate: true })

// 计算滑块left位置
const sliderThumbLeft = computed(() => {
  if (!modernSliderTrack.value) return '0px'
  const trackWidth = modernSliderTrack.value.getBoundingClientRect().width
  const thumbWidth = 48
  const maxLeft = trackWidth - thumbWidth
  return `${(sliderProgress.value / 100) * maxLeft}px`
})

const toggleMode = async () => {
  console.log('toggleMode called, current isRegister:', isRegister.value)
  isRegister.value = !isRegister.value
  console.log('new isRegister:', isRegister.value)
  error.value = ''
  errorVisible.value = false
  success.value = ''
  successVisible.value = false
  sliderCompleted.value = false
  sliderProgress.value = 0
  confirmPassword.value = ''
  username.value = ''
  password.value = ''
  showPassword.value = false
  showConfirmPassword.value = false

  // 等待DOM更新后重新定位
  await nextTick()
}


const handleSubmit = async () => {
  if (isRegister.value) {
    await handleRegister()
  } else {
    await handleLogin()
  }
}

const handleLogin = async () => {
  if (!username.value || !password.value) {
    error.value = '请输入用户名或密码'
    return
  }

  loading.value = true
  error.value = ''
  errorVisible.value = false

  try {
    const response = await login({
      username: username.value,
      password: password.value
    })

    // 保存token和用户信息到store
    authStore.setToken(response.token)
    authStore.setUser({
      id: response.id,
      username: response.username,
      displayName: response.displayName,
      email: response.email,
      phone: response.phone,
      avatar: response.avatar,
      isActive: response.isActive,
      isSuperAdmin: response.isSuperAdmin,
      lastLoginAt: response.lastLoginAt,
      lastLoginIp: response.lastLoginIp,
      loginCount: response.loginCount,
      createdAt: response.createdAt,
      updatedAt: response.updatedAt,
      roles: response.roles,
      permissions: response.permissions
    })

    // 调试信息
    console.log('🎯 登录成功，用户信息:', {
      username: response.username,
      isSuperAdmin: response.isSuperAdmin,
      isSuperAdminType: typeof response.isSuperAdmin,
      roles: response.roles,
      permissions: response.permissions,
      permissionsCount: response.permissions?.length || 0
    })

    // 跳转到首页
    router.push('/')
  } catch (err: any) {
    console.error('登录失败:', err)
    if (err.response?.data?.error) {
      error.value = err.response.data.error
    } else {
      error.value = '登录失败，请检查网络连接'
    }
    errorVisible.value = true

    // 3秒后开始淡出，3.5秒后完全隐藏
    setTimeout(() => {
      error.value = ''
      setTimeout(() => {
        errorVisible.value = false
      }, 500)
    }, 3000)
  } finally {
    loading.value = false
  }
}

const handleRegister = async () => {
  if (!username.value || !password.value || !confirmPassword.value) {
    error.value = '请填写所有字段'
    return
  }

  if (password.value !== confirmPassword.value) {
    error.value = '两次输入的密码不一致'
    return
  }

  loading.value = true
  error.value = ''
  errorVisible.value = false

  try {
    const response = await register({
      username: username.value,
      password: password.value,
      confirmPassword: confirmPassword.value,
      displayName: username.value, // 默认使用用户名作为显示名称
      email: '', // 可选字段
      phone: '' // 可选字段
    })

    // 显示成功提示并切换到登录模式
    success.value = '注册成功，请登录'
    successVisible.value = true
    error.value = ''
    errorVisible.value = false

    // 清空表单
    username.value = ''
    password.value = ''
    confirmPassword.value = ''

    // 切换到登录模式
    setTimeout(() => {
      isRegister.value = false
      successVisible.value = false
    }, 2000)
    isRegister.value = false
    sliderCompleted.value = false
    sliderProgress.value = 0
    confirmPassword.value = ''
    username.value = ''
    password.value = ''

    // 2.5秒后开始淡出，3秒后完全隐藏
    setTimeout(() => {
      success.value = ''
      setTimeout(() => {
        successVisible.value = false
      }, 500)
    }, 2500)
  } catch (err: any) {
    console.error('注册失败:', err)
    if (err.response?.data?.error) {
      error.value = err.response.data.error
    } else {
      error.value = '注册失败，请检查网络连接'
    }
    errorVisible.value = true

    // 3秒后开始淡出，3.5秒后完全隐藏
    setTimeout(() => {
      error.value = ''
      setTimeout(() => {
        errorVisible.value = false
      }, 500)
    }, 3000)
  } finally {
    loading.value = false
  }
}

// 新版滑块验证方法
const handleModernSliderStart = (event: MouseEvent | TouchEvent) => {
  if (sliderCompleted.value) return

  event.preventDefault()
  isSliderDragging.value = true
  sliderInitialProgress.value = sliderProgress.value

  // 获取起始位置
  const clientX = 'touches' in event ? event.touches[0].clientX : event.clientX
  sliderStartX.value = clientX

  // 添加高性能事件监听器
  const handleMove = (e: MouseEvent | TouchEvent) => {
    e.preventDefault()
    handleModernSliderMove(e)
  }
  const handleEnd = () => handleModernSliderEnd()

  // 使用高性能的事件监听
  document.addEventListener('mousemove', handleMove, { passive: false })
  document.addEventListener('touchmove', handleMove, { passive: false })
  document.addEventListener('mouseup', handleEnd, { passive: true })
  document.addEventListener('touchend', handleEnd, { passive: true })
}

const handleModernSliderMove = (event: MouseEvent | TouchEvent) => {
  if (!isSliderDragging.value || sliderCompleted.value || !modernSliderTrack.value) return

  // 取消之前的动画帧
  if (animationFrame) {
    cancelAnimationFrame(animationFrame)
  }

  // 使用requestAnimationFrame优化性能
  animationFrame = requestAnimationFrame(() => {
    const clientX = 'touches' in event ? event.touches[0].clientX : event.clientX
    const trackRect = modernSliderTrack.value!.getBoundingClientRect()
    const trackWidth = trackRect.width

    // 计算鼠标在轨道上的相对位置
    const relativeX = clientX - trackRect.left
    const clampedX = Math.max(0, Math.min(trackWidth, relativeX))

    // 计算进度（基于滑块在轨道中的实际位置）
    const newProgress = (clampedX / trackWidth) * 100

    // 直接更新进度，不使用响应式延迟
    sliderProgress.value = newProgress

    // 检查是否完成验证（90%以上就算完成，立即响应）
    if (newProgress >= 90) {
      sliderCompleted.value = true
      sliderProgress.value = 100

      // 立即清理事件监听器
      document.removeEventListener('mousemove', handleModernSliderMove)
      document.removeEventListener('touchmove', handleModernSliderMove)
      document.removeEventListener('mouseup', handleModernSliderEnd)
      document.removeEventListener('touchend', handleModernSliderEnd)
      isSliderDragging.value = false
    }
  })
}

const handleModernSliderEnd = () => {
  isSliderDragging.value = false

  // 取消动画帧
  if (animationFrame) {
    cancelAnimationFrame(animationFrame)
    animationFrame = null
  }

  // 如果没有完成验证，重置到初始位置
  if (!sliderCompleted.value) {
    sliderProgress.value = 0
  }

  // 确保清理所有事件监听器
  document.removeEventListener('mousemove', handleModernSliderMove)
  document.removeEventListener('touchmove', handleModernSliderMove)
  document.removeEventListener('mouseup', handleModernSliderEnd)
  document.removeEventListener('touchend', handleModernSliderEnd)
}

const handleModernSliderClick = (event: MouseEvent) => {
  if (sliderCompleted.value) return

  // 点击轨道直接完成验证
  sliderCompleted.value = true
  sliderProgress.value = 100
}
</script>

<style scoped>
/* 表单容器样式 */
.form-container {
  min-width: 400px;
  max-width: 480px;
  transition: all 0.5s cubic-bezier(0.4, 0, 0.2, 1);
}

/* 表单内容区域 */
.form-content {
  position: relative;
  min-height: 300px;
}

/* 表单区域切换动画 */
.form-section {
  opacity: 0;
  transform: translateX(30px);
  transition: all 0.5s cubic-bezier(0.4, 0, 0.2, 1);
}

.form-section.active {
  opacity: 1;
  transform: translateX(0);
}

/* 输入框样式 */
.neon-input {
  position: relative;
  transition: all 0.3s ease;
  appearance: none;
  -webkit-appearance: none;
  height: 56px;
  font-size: 16px;
  padding: 0 1.5rem;
  border: 3px solid rgba(255, 255, 255, 0.9);
  border-radius: 9999px;
  background: rgba(0, 0, 0, 0.45);
  box-shadow: inset 0 -6px 12px rgba(0, 0, 0, 0.35);
  color: #ffffff;
  width: 100%;
  max-width: 300px;
  margin: 0 auto 0 0;
}

/* 密码输入框特殊样式 */
.neon-input.password-input {
  position: relative; /* 让按钮相对于输入框定位 */
  padding-right: 3rem !important; /* 强制为按钮留出空间 */
}

.neon-input:focus {
  outline: none;
  box-shadow:
    inset 0 -6px 12px rgba(0, 0, 0, 0.35),
    0 6px 20px rgba(255, 77, 109, 0.12),
    0 0 30px rgba(255, 205, 107, 0.10),
    0 0 60px rgba(0, 255, 153, 0.06);
  border-color: rgba(255, 77, 109, 0.6);
  transform: translateY(-1px);
}

.neon-input::placeholder {
  color: rgba(255, 255, 255, 0.5);
}

/* 字段组样式 */
.field-group {
  margin-bottom: 1.5rem;
  display: flex;
  align-items: center;
  gap: 1rem;
}

/* 输入框容器样式 */
.input-container {
  position: relative;
  flex: 1;
}

/* 密码输入框样式 */
.neon-input.password-input {
  position: relative; /* 让按钮相对于输入框定位 */
  padding-right: 3rem !important; /* 强制为按钮留出空间 */
}

/* 密码切换按钮样式 */
.password-toggle-btn {
  position: absolute;
  right: 7rem; /* 相对于输入框的padding区域定位 */
  top: 50%;
  transform: translateY(-50%);
  background: none;
  border: none;
  cursor: pointer;
  padding: 0.25rem;
  border-radius: 0.25rem;
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(255, 255, 255, 0.6);
  transition: all 0.2s ease;
  z-index: 20; /* 提高z-index确保在输入框内部显示 */
  width: 2rem;
  height: 2rem;
  pointer-events: auto;
}

.password-toggle-btn:hover {
  color: rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.1);
}

.password-toggle-btn:focus {
  outline: none;
  /* 移除外边框样式 */
}

/* 密码图标样式 */
.password-icon {
  width: 1.25rem;
  height: 1.25rem;
  transition: all 0.2s ease;
}

.password-icon.visible {
  color: rgba(255, 77, 109, 0.8);
}

/* 标签样式 */
.field-label {
  flex-shrink: 0;
  width: 80px;
  text-align: right;
}

/* 确认密码和滑块的过渡动画 */
.confirm-password-transition,
.slider-transition {
  opacity: 0;
  transform: translateY(-10px);
  transition: all 0.4s cubic-bezier(0.4, 0, 0.2, 1);
  max-height: 0;
  overflow: hidden;
}

.confirm-password-transition.visible,
.slider-transition.visible {
  opacity: 1;
  transform: translateY(0);
  max-height: 200px;
}

/* 标题切换动画 */
.title-transition {
  transition: all 0.5s cubic-bezier(0.4, 0, 0.2, 1);
  transform-origin: center;
}

.register-title {
  animation: titleFadeIn 0.5s ease-out;
}

@keyframes titleFadeIn {
  0% {
    opacity: 0;
    transform: translateY(-10px) scale(0.95);
  }
  100% {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

/* 按钮样式 */
.neon-button {
  position: relative;
  overflow: visible;
  height: 50px;
  border-radius: 9999px;
  background: linear-gradient(90deg, #ff4d6d 0%, #ff8566 45%, #ffd86b 100%);
  color: #fff;
  border: none;
  padding: 0 2rem;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 0.4px;
  cursor: pointer;
  transition: all 0.3s ease;
  box-shadow: 0 10px 30px rgba(255, 77, 109, 0.14), inset 0 -4px rgba(255, 255, 255, 0.03);
}

.neon-button:hover:not(:disabled) {
  transform: translateY(-2px);
  box-shadow: 0 15px 40px rgba(255, 77, 109, 0.2), inset 0 -4px rgba(255, 255, 255, 0.03);
}

.neon-button:active:not(:disabled) {
  transform: translateY(0);
}

.neon-button:disabled {
  background: linear-gradient(90deg, #9ca3af 0%, #d1d5db 100%);
  cursor: not-allowed;
  box-shadow: none;
}

.neon-button::after {
  content: "";
  position: absolute;
  inset: -8px;
  border-radius: 9999px;
  background: radial-gradient(ellipse at center, rgba(255, 77, 109, 0.12), transparent 50%);
  filter: blur(20px);
  z-index: -1;
  opacity: 0.8;
  transition: opacity 0.3s ease;
}

.neon-button:hover:not(:disabled)::after {
  opacity: 1;
}

/* 链接样式 */
.link-neon {
  color: #e6e6e6;
  text-decoration: none;
  position: relative;
  transition: color 0.3s ease;
}

.link-neon:hover {
  color: #ffffff;
}

.link-neon::after {
  content: "";
  position: absolute;
  left: 50%;
  transform: translateX(-50%);
  bottom: -6px;
  width: 0%;
  height: 2px;
  border-radius: 999px;
  background: linear-gradient(90deg, rgba(255, 77, 109, 0.9), rgba(255, 205, 107, 0.9), rgba(0, 255, 153, 0.9));
  transition: width 0.3s ease;
}

.link-neon:hover::after {
  width: 100%;
}


/* 统一提示样式（浮动通知） */
.success-notification {
  position: fixed;
  top: 50px;
  left: 50%;
  transform: translateX(-50%);
  border: 2px solid rgba(255, 255, 255, 0.2);
  border-radius: 20px;
  padding: 0.875rem 1.5rem;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.75rem;
  backdrop-filter: blur(20px);
  box-shadow: inset 0 0 40px rgba(255, 255, 255, 0.1);
  z-index: 1000;
  animation: successFloatIn 0.6s cubic-bezier(0.4, 0, 0.2, 1);
}

/* 成功提示样式 */
.success-notification:not(.error-notification) {
  background: linear-gradient(135deg, rgba(34, 197, 94, 0.95), rgba(59, 130, 246, 0.95));
  box-shadow:
    0 12px 40px rgba(34, 197, 94, 0.3),
    0 0 60px rgba(34, 197, 94, 0.2),
    inset 0 0 40px rgba(255, 255, 255, 0.1);
}

/* 错误提示样式 */
.success-notification.error-notification {
  background: linear-gradient(135deg, rgba(239, 68, 68, 0.95), rgba(220, 38, 38, 0.95));
  box-shadow:
    0 12px 40px rgba(239, 68, 68, 0.3),
    0 0 60px rgba(239, 68, 68, 0.2),
    inset 0 0 40px rgba(255, 255, 255, 0.1);
}

.success-icon, .error-icon {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: white;
  font-weight: bold;
  font-size: 14px;
  box-shadow: 0 4px 12px rgba(34, 197, 94, 0.4);
  animation: successIconBounce 0.6s cubic-bezier(0.4, 0, 0.2, 1);
}

.success-icon {
  background: linear-gradient(135deg, rgba(34, 197, 94, 0.9), rgba(59, 130, 246, 0.9));
  box-shadow: 0 4px 12px rgba(34, 197, 94, 0.4);
}

.error-icon {
  background: linear-gradient(135deg, rgba(239, 68, 68, 0.9), rgba(220, 38, 38, 0.9));
  box-shadow: 0 4px 12px rgba(239, 68, 68, 0.4);
}

.success-text {
  color: #ffffff;
  font-size: 14px;
  font-weight: 600;
  text-align: center;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.1);
}

.success-glow {
  position: absolute;
  inset: -4px;
  border-radius: 20px;
  filter: blur(8px);
  opacity: 0.6;
  animation: successGlowPulse 2s ease-in-out infinite;
}

.success-notification:not(.error-notification) .success-glow {
  background: radial-gradient(circle, rgba(34, 197, 94, 0.2), transparent 70%);
}

.success-notification.error-notification .success-glow {
  background: radial-gradient(circle, rgba(239, 68, 68, 0.2), transparent 70%);
}

@keyframes successFloatIn {
  0% {
    opacity: 0;
    transform: translateX(-50%) translateY(-80px) scale(0.9);
  }
  100% {
    opacity: 1;
    transform: translateX(-50%) translateY(0) scale(1);
  }
}

@keyframes successIconBounce {
  0% {
    transform: scale(0);
  }
  50% {
    transform: scale(1.2);
  }
  100% {
    transform: scale(1);
  }
}

@keyframes successGlowPulse {
  0%, 100% {
    opacity: 0.4;
    transform: scale(1);
  }
  50% {
    opacity: 0.8;
    transform: scale(1.02);
  }
}

.success-notification.fade-out {
  animation: successFadeOut 0.5s cubic-bezier(0.4, 0, 0.2, 1) forwards;
}

@keyframes successFadeOut {
  0% {
    opacity: 1;
    transform: translateX(-50%) translateY(0) scale(1);
  }
  100% {
    opacity: 0;
    transform: translateX(-50%) translateY(-10px) scale(0.95);
  }
}

/* 响应式设计 */
@media (max-width: 640px) {
  .form-container {
    min-width: 350px;
    margin: 0 1rem;
  }

  .field-group {
    flex-direction: column;
    align-items: flex-start;
    gap: 0.5rem;
  }

  .field-label {
    width: auto;
    text-align: left;
  }

  .neon-input {
    height: 50px;
    font-size: 16px;
    max-width: 280px;
  }

  .password-input {
    padding-right: 2.5rem; /* 移动端为按钮留出空间 */
  }

  .neon-input.password-input {
    padding-right: 2.5rem; /* 移动端密码输入框右边距 */
  }

  .password-toggle-btn {
    right: 1.5rem; /* 移动端相对于输入框的padding区域定位 */
    padding: 0.2rem;
    width: 1.25rem;
    height: 1.25rem;
  }

  .password-icon {
    width: 1.125rem;
    height: 1.125rem;
  }

  .neon-button {
    height: 45px;
    font-size: 16px;
  }

  /* 新版滑块样式 */
  .modern-slider-container {
    height: 55px;
    max-width: 280px;
  }

  .modern-slider-thumb {
    width: 44px;
    height: 44px;
    top: 5.5px;
  }

  .slider-text {
    font-size: 13px;
  }

  .success-notification {
    top: 40px;
    padding: 0.75rem 1.25rem;
    max-width: 90vw;
  }

  .success-icon, .error-icon {
    width: 20px;
    height: 20px;
    font-size: 12px;
  }

  .success-text {
    font-size: 13px;
  }
}

/* 新版滑块样式 - 桌面端 */
.slider-field-transition {
  opacity: 0;
  transform: translateY(-10px);
  transition: all 0.4s cubic-bezier(0.4, 0, 0.2, 1);
  max-height: 0;
  overflow: hidden;
}

.slider-field-transition.visible {
  opacity: 1;
  transform: translateY(0);
  max-height: 200px;
}

.modern-slider-container {
  width: 100%;
  max-width: 320px;
  height: 60px;
  position: relative;
  margin-top: 0.5rem;
  margin-left: auto;
  margin-right: auto;
}

.modern-slider-track {
  width: 100%;
  height: 100%;
  background: rgba(0, 0, 0, 0.6);
  border: 2px solid rgba(255, 255, 255, 0.2);
  border-radius: 30px;
  position: relative;
  overflow: hidden;
  cursor: pointer;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  backdrop-filter: blur(10px);
}

.modern-slider-track.completed {
  background: linear-gradient(90deg, rgba(34, 197, 94, 0.2), rgba(59, 130, 246, 0.2));
  border-color: rgba(34, 197, 94, 0.5);
  box-shadow:
    0 0 30px rgba(34, 197, 94, 0.3),
    inset 0 0 30px rgba(34, 197, 94, 0.1);
}

.slider-progress {
  height: 100%;
  background: linear-gradient(90deg, rgba(255, 77, 109, 0.8), rgba(255, 205, 107, 0.8));
  border-radius: 28px;
  transition: width 0.05s ease-out;
  position: absolute;
  left: 0;
  top: 0;
  will-change: width;
}

.modern-slider-track.completed .slider-progress {
  background: linear-gradient(90deg, rgba(34, 197, 94, 0.8), rgba(59, 130, 246, 0.8));
}

.modern-slider-thumb {
  width: 48px;
  height: 48px;
  background: linear-gradient(135deg, rgba(255, 77, 109, 0.95), rgba(255, 205, 107, 0.95));
  border-radius: 50%;
  position: absolute;
  top: 6px;
  left: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: grab;
  transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
  box-shadow:
    0 8px 25px rgba(255, 77, 109, 0.4),
    0 4px 12px rgba(0, 0, 0, 0.2);
  z-index: 3;
  user-select: none;
  will-change: left;
}

.modern-slider-thumb.dragging {
  transition: none; /* 拖拽时移除过渡动画，确保实时跟随 */
  cursor: grabbing;
}

.modern-slider-thumb:active {
  transform: scale(0.95);
}

.modern-slider-thumb.completed {
  background: linear-gradient(135deg, rgba(34, 197, 94, 0.95), rgba(59, 130, 246, 0.95));
  box-shadow:
    0 8px 25px rgba(34, 197, 94, 0.4),
    0 4px 12px rgba(0, 0, 0, 0.2);
}

.thumb-icon {
  font-size: 18px;
  font-weight: bold;
  color: white;
  transition: all 0.3s ease;
  z-index: 2;
  position: relative;
}

.thumb-glow {
  position: absolute;
  inset: -8px;
  border-radius: 50%;
  opacity: 0;
  transition: opacity 0.3s ease;
}

.modern-slider-thumb:hover .thumb-glow {
  opacity: 1;
}

.modern-slider-thumb:not(.completed) .thumb-glow {
  background: radial-gradient(circle, rgba(255, 77, 109, 0.3), transparent 70%);
}

.modern-slider-thumb.completed .thumb-glow {
  background: radial-gradient(circle, rgba(34, 197, 94, 0.3), transparent 70%);
}

.slider-text {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  font-size: 14px;
  font-weight: 500;
  color: rgba(255, 255, 255, 0.8);
  transition: all 0.3s ease;
  z-index: 1;
  pointer-events: none;
}

.slider-text .success-text {
  color: rgba(34, 197, 94, 0.9);
  font-weight: 600;
}

.modern-slider-track.completed .slider-text {
  opacity: 0.9;
}
</style>

