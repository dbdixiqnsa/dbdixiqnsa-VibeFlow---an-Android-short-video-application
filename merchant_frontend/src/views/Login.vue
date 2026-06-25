<template>
  <div class="login-container">
    <!-- 左侧品牌区域 -->
    <div class="brand-section">
      <div class="brand-content">
        <div class="logo">
          <svg viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
            <path d="M20 7H4C2.89543 7 2 7.89543 2 9V19C2 20.1046 2.89543 21 4 21H20C21.1046 21 22 20.1046 22 19V9C22 7.89543 21.1046 7 20 7Z" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M16 3H8C6.89543 3 6 3.89543 6 5V7H18V5C18 3.89543 17.1046 3 16 3Z" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <circle cx="9" cy="12" r="1" fill="currentColor"/>
            <circle cx="12" cy="12" r="1" fill="currentColor"/>
            <circle cx="15" cy="12" r="1" fill="currentColor"/>
            <circle cx="9" cy="15" r="1" fill="currentColor"/>
            <circle cx="12" cy="15" r="1" fill="currentColor"/>
            <circle cx="15" cy="15" r="1" fill="currentColor"/>
          </svg>
        </div>
        <h1 class="brand-title">VibeFlow</h1>
        <h2 class="brand-subtitle">商家后台管理系统</h2>
        <p class="brand-description">
          专业的短视频电商解决方案<br>
          为您的店铺提供全方位的数据分析和管理工具
        </p>
        <div class="features">
          <div class="feature-item">
            <div class="feature-icon">📊</div>
            <span>数据统计</span>
          </div>
          <div class="feature-item">
            <div class="feature-icon">📦</div>
            <span>商品管理</span>
          </div>
          <div class="feature-item">
            <div class="feature-icon">💰</div>
            <span>营收分析</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 右侧登录区域 -->
    <div class="login-section">
      <div class="login-card">
        <!-- 顶部右上角二维码切换按钮 -->
        <div class="qr-toggle" v-if="!showQr">
          <el-button type="text" @click="switchToQrLogin" title="扫码登录">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
              <rect x="3" y="3" width="6" height="6" stroke="currentColor" stroke-width="1.5"/>
              <rect x="15" y="3" width="6" height="6" stroke="currentColor" stroke-width="1.5"/>
              <rect x="3" y="15" width="6" height="6" stroke="currentColor" stroke-width="1.5"/>
            </svg>
          </el-button>
        </div>
        <div class="qr-toggle" v-else>
          <el-button type="text" @click="switchToPasswordLogin" title="返回登录">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
              <path d="M15 18l-6-6 6-6" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/>
            </svg>
          </el-button>
        </div>
        <transition name="header-fade" mode="out-in">
          <div class="login-header" :key="showQr ? 'qr' : 'form'">
            <template v-if="!showQr">
              <h1 class="login-title">商家登录</h1>
              <p class="login-subtitle">请输入您的VibeFlow账号密码登录管理系统</p>
            </template>
            <template v-else>
              <h1 class="login-title">扫码登录</h1>
              <p class="login-subtitle">使用vibeFlow app扫码登录</p>
            </template>
          </div>
        </transition>

        <transition name="slide" mode="out-in">
          <div class="login-panel" :key="showQr ? 'qr' : 'form'">
            <template v-if="!showQr">
            <el-form
              ref="loginFormRef"
              :model="loginForm"
              :rules="loginRules"
              label-position="top"
              class="login-form"
              @submit.prevent="handleLogin"
            >
              <el-form-item label="用户名" prop="username">
                <el-input
                  v-model="loginForm.username"
                  placeholder="请输入用户名"
                  size="large"
                  clearable
                >
                  <template #prefix>
                    <svg class="input-icon" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                      <path d="M20 21V19C20 17.9391 19.5786 16.9217 18.8284 16.1716C18.0783 15.4214 17.0609 15 16 15H8C6.93913 15 5.92172 15.4214 5.17157 16.1716C4.42143 16.9217 4 17.9391 4 19V21M16 7C16 9.20914 14.2091 11 12 11C9.79086 11 8 9.20914 8 7C8 4.79086 9.79086 3 12 3C14.2091 3 16 4.79086 16 7Z" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <el-form-item label="密码" prop="password">
                <el-input
                  v-model="loginForm.password"
                  type="password"
                  placeholder="请输入密码"
                  size="large"
                  show-password
                >
                  <template #prefix>
                    <svg class="input-icon" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                      <rect x="3" y="11" width="18" height="11" rx="2" ry="2" stroke="currentColor" stroke-width="2"/>
                      <circle cx="12" cy="16" r="1" fill="currentColor"/>
                      <path d="M7 11V7C7 4.23858 9.23858 2 12 2C14.7614 2 17 4.23858 17 7V11" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <el-form-item>
                <div class="actions">
                  <div v-if="!showQr" class="login-actions">
                    <el-button
                      type="primary"
                      size="large"
                      :loading="loading"
                      @click="handleLogin"
                      class="login-button"
                    >
                      <span v-if="!loading">登录</span>
                      <span v-else>登录中...</span>
                    </el-button>
                  </div>
                  <div v-else class="qr-actions" style="display:flex;justify-content:center">
                    <el-button type="text" @click="switchToPasswordLogin" class="qr-back">返回账号登录</el-button>
                  </div>
                </div>
              </el-form-item>
            </el-form>
          </template>

          <template v-else>
            <div class="qr-wrapper">
              <div class="qr-card">
                <div class="qr-image" aria-hidden="true">
                  <img
                    v-if="qrCodeDataUrl && qrStatus === 'waiting'"
                    :src="qrCodeDataUrl"
                    alt="登录二维码"
                    width="160"
                    height="160"
                  />
                  <div v-else-if="qrStatus === 'scanned'" class="qr-scanned">
                    <div class="scanned-icon">✅</div>
                    <p>扫码成功</p>
                  </div>
                  <div v-else class="qr-loading">
                    <div class="loading-spinner"></div>
                    <p>生成二维码中...</p>
                  </div>
                </div>
                <div class="qr-text">
                  <!-- 去除标题与副标题，仅保留状态提示 -->
                  <p v-if="qrStatus === 'waiting'" class="qr-status waiting">
                    <span class="status-dot"></span>
                    等待扫码...
                  </p>
                  <p v-else-if="qrStatus === 'scanned'" class="qr-status scanned">
                    <span class="status-dot scanned"></span>
                    已扫码，等待确认...
                  </p>
                  <p v-else-if="qrStatus === 'expired'" class="qr-status expired">
                    <span class="status-dot expired"></span>
                    二维码已过期
                  </p>
                </div>
                <div class="qr-actions">
                  <el-button
                    type="text"
                    @click="generateQrCode"
                    class="refresh-qr-btn"
                    :disabled="!qrCodeDataUrl"
                  >
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                      <path d="M4 4V9H4.58205M4.58205 9C5.15001 8.16563 5.95412 7.51428 6.89691 7.12004C7.8397 6.72581 8.87743 6.60684 9.87889 6.77907C10.8803 6.9513 11.7972 7.40664 12.5069 8.08637C13.2166 8.7661 13.6855 9.63688 13.8511 10.5678M4.58205 9H9M20 20V15H19.418M19.418 15C18.85 15.8344 18.0459 16.4857 17.1031 16.8799C16.1603 17.2742 15.1226 17.3932 14.1211 17.2209C13.1197 17.0487 12.2028 16.5934 11.4931 15.9136C10.7834 15.2339 10.3145 14.3631 10.1489 13.4322M19.418 15H15" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
                    </svg>
                    刷新二维码
                  </el-button>
                </div>
              </div>
            </div>
          </template>
          </div>
        </transition>

        <div v-if="errorMessage" class="error-message">
          <el-alert
            :title="errorMessage"
            type="error"
            :closable="false"
            show-icon
            class="error-alert"
          />
        </div>

        <div class="login-footer">
          <p class="footer-text">
            登录即表示您同意我们的
            <a href="#" class="link">服务条款</a> 和
            <a href="#" class="link">隐私政策</a>
          </p>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, onUnmounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { authApi, type QrLoginStatus } from '../api/auth'
import QRCode from 'qrcode'

const router = useRouter()
const route = useRoute()

// 组件挂载时检查是否被封禁跳转过来的
onMounted(() => {
  if (route.query.banned === '1') {
    const banMessage = route.query.message as string || '商家账号状态异常'
    ElMessageBox.alert(banMessage, '账号状态异常', {
      confirmButtonText: '确定',
      type: 'warning'
    }).then(() => {
      // 清除URL参数
      router.replace({ path: '/login', query: {} })
    })
  }
})

const loginForm = reactive({
  username: '',
  password: ''
})

const loginRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' }
  ]
}

const loading = ref(false)
const errorMessage = ref('')
const loginFormRef = ref()
// 是否显示二维码登录视图
const showQr = ref(false)
// 二维码相关
const qrCodeDataUrl = ref('')
const qrSessionId = ref('')
const qrStatus = ref<'waiting' | 'confirmed' | 'expired'>('waiting')
const qrCheckInterval = ref<NodeJS.Timeout | null>(null)
// 用于防止登录成功后轮询继续发起请求
const isQrPollingActive = ref(false)

const handleLogin = async () => {
  if (!loginFormRef.value) return

  try {
    await loginFormRef.value.validate()
  } catch {
    return
  }

  loading.value = true
  errorMessage.value = ''

  try {
    const response = await authApi.login({
      username: loginForm.username,
      password: loginForm.password
    })

    // 保存token到localStorage
    localStorage.setItem('merchant_token', response.token)
    localStorage.setItem('merchant_store', JSON.stringify(response.store))

    // 直接跳转到控制台
    router.push('/dashboard')
  } catch (error: any) {
    const status = error.response?.status
    const errorMsg = error.response?.data?.error

    let displayMessage = '登录失败，请稍后重试'

    if (status === 403) {
      if (errorMsg?.includes('已被暂停')) {
        displayMessage = '您的商家账号已被暂停，如有疑问请联系客服'
      } else if (errorMsg?.includes('已被关闭')) {
        displayMessage = '您的商家账号已被关闭'
      } else if (errorMsg?.includes('账号状态异常')) {
        displayMessage = '商家账号状态异常，请联系客服'
      } else if (errorMsg?.includes('店铺未创建或未通过审批')) {
        displayMessage = '您的商家申请尚未通过审批。如有疑问，请联系客服或等待审批结果。'
      } else {
        displayMessage = errorMsg || '登录失败，请稍后重试'
      }
    } else if (status === 401 && errorMsg?.includes('用户名或密码错误')) {
      displayMessage = '用户名或密码错误，请检查后重新输入'
    } else if (status === 400 && errorMsg?.includes('参数缺失')) {
      displayMessage = '请输入完整的登录信息'
    } else if (errorMsg) {
      displayMessage = errorMsg
    }

    // 使用弹窗显示错误提示
    ElMessageBox.alert(displayMessage, '登录失败', {
      confirmButtonText: '确定',
      type: 'error'
    })
  } finally {
    loading.value = false
  }
}

// 生成二维码
const generateQrCode = async () => {
  try {
    const response = await authApi.generateQrCode()
    qrSessionId.value = response.sessionId

    // 生成二维码图片
    qrCodeDataUrl.value = await QRCode.toDataURL(response.qrContent, {
      width: 160,
      margin: 1,
      color: {
        dark: '#000000',
        light: '#FFFFFF'
      }
    })

    // 重置状态为等待扫码
    qrStatus.value = 'waiting'

    // 开始轮询检查登录状态
    startQrCheckPolling()
  } catch (error: any) {
    ElMessage.error('生成二维码失败')
    console.error('Generate QR code failed:', error)
    // 停止轮询，避免继续用旧的sessionId查询导致400错误
    stopQrCheckPolling()
    qrCodeDataUrl.value = ''
    qrSessionId.value = ''
  }
}

// 开始轮询检查二维码登录状态
const startQrCheckPolling = () => {
  qrStatus.value = 'waiting'
  isQrPollingActive.value = true
  qrCheckInterval.value = setInterval(async () => {
    // 登录成功后阻止继续发起请求
    if (!qrSessionId.value || !isQrPollingActive.value) return

    try {
      const status: QrLoginStatus = await authApi.checkQrLoginStatus(qrSessionId.value)

      // 再次检查，因为异步操作可能导致状态变化
      if (!isQrPollingActive.value) return

      if (status.status === 'scanned') {
        // 已扫码，等待确认 - 隐藏二维码，显示待确认状态
        qrStatus.value = 'scanned'
        qrCodeDataUrl.value = '' // 隐藏二维码
      } else if (status.status === 'waiting' && qrStatus.value === 'scanned') {
        // 从扫码状态回到等待状态（用户取消了操作）
        qrStatus.value = 'waiting'
        generateQrCode() // 重新生成二维码
      } else if (status.status === 'confirmed' && status.token && status.store) {
        // 登录成功
        isQrPollingActive.value = false // 立即阻止后续请求
        stopQrCheckPolling()
        localStorage.setItem('merchant_token', status.token)
        localStorage.setItem('merchant_store', JSON.stringify(status.store))

        // 直接跳转到控制台
        router.push('/dashboard')
      } else if (status.status === 'expired') {
        // 登录过期
        stopQrCheckPolling()
        ElMessage.error('二维码已过期，请重新生成')
        qrCodeDataUrl.value = ''
        qrSessionId.value = ''
        qrStatus.value = 'waiting'
      }
    } catch (error: any) {
      // 登录成功后不处理错误（可能是上一个轮询的请求）
      if (!isQrPollingActive.value) return

      console.error('Check QR login status failed:', error)
      const status = error.response?.status
      const errorMsg = error.response?.data?.error

      if (status === 400 && errorMsg?.includes('无效的登录会话')) {
        // 会话已失效或被清理，重新生成二维码
        stopQrCheckPolling()
        ElMessage.error('登录会话已过期，请重新扫码')
        generateQrCode()
      } else if (status === 400) {
        // 其他400错误（参数错误等），停止轮询
        stopQrCheckPolling()
        qrCodeDataUrl.value = ''
        qrSessionId.value = ''
        qrStatus.value = 'waiting'
      }
    }
  }, 2000) // 每2秒检查一次
}

// 停止轮询
const stopQrCheckPolling = () => {
  isQrPollingActive.value = false
  if (qrCheckInterval.value) {
    clearInterval(qrCheckInterval.value)
    qrCheckInterval.value = null
  }
}

// 切换到二维码登录时生成二维码
const switchToQrLogin = () => {
  showQr.value = true
  // 先停止可能存在的旧轮询
  stopQrCheckPolling()
  generateQrCode()
}

// 切换回密码登录时停止轮询
const switchToPasswordLogin = () => {
  showQr.value = false
  stopQrCheckPolling()
  qrCodeDataUrl.value = ''
  qrSessionId.value = ''
}

// 组件卸载时清理定时器
onUnmounted(() => {
  stopQrCheckPolling()
})
</script>

<style scoped>
.login-container {
  min-height: 100vh;
  display: flex;
  background: #f8fafc;
}

/* 左侧品牌区域 */
.brand-section {
  flex: 1;
  background: linear-gradient(135deg, #1e293b 0%, #334155 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 60px;
  position: relative;
  overflow: hidden;
}

.brand-section::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: url('data:image/svg+xml,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><defs><pattern id="grain" width="100" height="100" patternUnits="userSpaceOnUse"><circle cx="25" cy="25" r="1" fill="white" opacity="0.03"/><circle cx="75" cy="75" r="1" fill="white" opacity="0.03"/><circle cx="50" cy="10" r="0.5" fill="white" opacity="0.02"/><circle cx="90" cy="40" r="0.5" fill="white" opacity="0.02"/></pattern></defs><rect width="100" height="100" fill="url(%23grain)"/></svg>');
}

.brand-content {
  color: white;
  text-align: center;
  max-width: 400px;
  position: relative;
  z-index: 1;
}

.logo {
  margin-bottom: 24px;
  display: inline-block;
}

.logo svg {
  width: 64px;
  height: 64px;
  color: #3b82f6;
}

.brand-title {
  font-size: 48px;
  font-weight: 700;
  margin: 0 0 8px 0;
  background: linear-gradient(135deg, #3b82f6 0%, #06b6d4 100%);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}

.brand-subtitle {
  font-size: 24px;
  font-weight: 500;
  margin: 0 0 16px 0;
  opacity: 0.9;
}

.brand-description {
  font-size: 16px;
  line-height: 1.6;
  margin: 0 0 40px 0;
  opacity: 0.8;
}

.features {
  display: flex;
  gap: 32px;
  justify-content: center;
}

.feature-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.feature-icon {
  font-size: 32px;
  opacity: 0.9;
}

.feature-item span {
  font-size: 14px;
  opacity: 0.8;
  font-weight: 500;
}

/* 右侧登录区域 */
.login-section {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 60px;
  background: white;
}

.login-card {
  width: 100%;
  max-width: 420px;
  background: white;
  border-radius: 16px;
  padding: 48px;
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.1), 0 10px 10px -5px rgba(0, 0, 0, 0.04);
  position: relative;
}

.login-header {
  text-align: center;
  margin-bottom: 0px;
}

.login-title {
  font-size: 32px;
  font-weight: 700;
  color: #1f2937;
  margin: 0 0 8px 0;
}

.login-subtitle {
  font-size: 16px;
  color: #6b7280;
  margin: 0;
}
.login-qr-note {
  /* removed - kept for backward compatibility (no display) */
  display: none;
}

.login-form {
  margin-bottom: 24px;
}

/* 固定面板高度防止切换时抖动 */
.login-panel {
  min-height: 280px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.login-form :deep(.el-form-item__label) {
  font-weight: 600;
  color: #374151;
  margin-bottom: 8px;
}

.login-form :deep(.el-input__wrapper) {
  border-radius: 12px;
  border: 2px solid #e5e7eb;
  box-shadow: none;
  transition: all 0.2s ease;
}

.login-form :deep(.el-input__wrapper:hover) {
  border-color: #d1d5db;
}

.login-form :deep(.el-input__wrapper.is-focus) {
  border-color: #3b82f6;
  box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
}

.qr-wrapper {
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 6px 0 0 0; /* 缩小与上方的间距 */
}
.qr-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px; /* 缩小卡片内元素间距 */
}
.qr-image {
  background: white;
  padding: 8px; /* 缩小图片内边距 */
  border-radius: 8px;
  box-shadow: 0 6px 18px rgba(0,0,0,0.08);
}
.qr-title {
  font-size: 16px;
  font-weight: 700;
  color: #111827;
  margin: 0;
}
.qr-subtitle {
  font-size: 14px;
  color: #6b7280;
  margin: 8px 0 0 0;
}
.qr-status {
  font-size: 13px;
  margin: 12px 0 0 0;
  display: flex;
  align-items: center;
  gap: 6px;
}
.qr-status.waiting {
  color: #059669;
}
.qr-status.scanned {
  color: #059669;
}
.qr-status.expired {
  color: #dc2626;
}
.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #059669;
  animation: pulse 2s infinite;
}
.status-dot.scanned {
  background: #059669;
  animation: none;
}
.status-dot.expired {
  background: #dc2626;
  animation: none;
}
.qr-scanned {
  width: 160px;
  height: 160px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  background: #f0fdf4;
  border: 2px solid #bbf7d0;
  border-radius: 8px;
}
.scanned-icon {
  font-size: 48px;
}
.qr-loading {
  width: 160px;
  height: 160px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
}
.loading-spinner {
  width: 32px;
  height: 32px;
  border: 3px solid #e5e7eb;
  border-top: 3px solid #3b82f6;
  border-radius: 50%;
  animation: spin 1s linear infinite;
}
.qr-back {
  margin-top: 8px;
  color: #374151;
}
.refresh-qr-btn {
  margin-top: 6px; /* 缩小刷新按钮与二维码之间的间距 */
  color: #3b82f6;
}
.refresh-qr-btn:disabled {
  color: #9ca3af;
}
.icon-button {
  width: 40px;
  height: 40px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
}

.qr-toggle {
  position: absolute;
  top: 8px;
  right: 12px;
  z-index: 5;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 6px;
  transition: background 0.12s ease;
}
.qr-toggle :deep(button) {
  padding: 0;
}
.qr-toggle:hover {
  background: rgba(0,0,0,0.04);
}

.input-icon {
  width: 20px;
  height: 20px;
  color: #6b7280;
  margin-right: 8px;
}

.login-button {
  width: 220px !important;
  height: 48px;
  border-radius: 12px;
  font-size: 16px;
  font-weight: 600;
  background: linear-gradient(135deg, #3b82f6 0%, #06b6d4 100%);
  border: none;
  transition: all 0.3s ease;
  margin: 0 auto !important;
}

.login-button:hover {
  transform: translateY(-1px);
  box-shadow: 0 10px 25px rgba(59, 130, 246, 0.3);
}
.actions {
  display: flex;
  justify-content: center;
  width: 100%;
}

.login-actions {
  display: flex;
  justify-content: center;
  align-items: center;
  width: 100%;
}

.error-message {
  margin-bottom: 24px;
}

.error-alert {
  border-radius: 12px;
  border: none;
}

.error-alert :deep(.el-alert__title) {
  font-weight: 500;
}

.login-footer {
  text-align: center;
  padding-top: 24px;
  border-top: 1px solid #e5e7eb;
}

.footer-text {
  font-size: 14px;
  color: #6b7280;
  margin: 0;
  line-height: 1.5;
}

.link {
  color: #3b82f6;
  text-decoration: none;
  font-weight: 500;
}

.link:hover {
  text-decoration: underline;
}

/* 过渡动画 */
/* 标题淡入淡出动画 */
.header-fade-enter-active,
.header-fade-leave-active {
  transition: opacity 0.3s ease;
}

.header-fade-enter-from,
.header-fade-leave-to {
  opacity: 0;
}

/* 内容滑动动画 */
.slide-enter-active,
.slide-leave-active {
  transition: all 0.4s ease;
}

.slide-enter-from {
  opacity: 0;
  transform: translateX(30px);
}

.slide-leave-to {
  opacity: 0;
  transform: translateX(-30px);
}

/* CSS动画 */
@keyframes spin {
  0% { transform: rotate(0deg); }
  100% { transform: rotate(360deg); }
}

@keyframes pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.5; }
}

/* 响应式设计 */
@media (max-width: 1024px) {
  .brand-section {
    display: none;
  }

  .login-section {
    flex: 1;
  }

  .login-card {
    max-width: 400px;
    padding: 32px;
  }
}

@media (max-width: 640px) {
  .login-container {
    padding: 16px;
  }

  .login-section {
    padding: 24px 16px;
  }

  .login-card {
    padding: 24px;
  }

  .login-title {
    font-size: 28px;
  }

  .brand-title {
    font-size: 36px;
  }

  .features {
    flex-direction: column;
    gap: 16px;
  }
}
</style>

