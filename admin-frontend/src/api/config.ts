import axios, { AxiosInstance, AxiosResponse, AxiosError } from 'axios'
import { useAuthStore } from '@/stores/auth'
import router from '@/router'

// 使用相对路径，通过Vite代理转发到后端
const api: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json'
  }
})

// 请求拦截器
api.interceptors.request.use(
  (config) => {
    const authStore = useAuthStore()
    // 优先从 Pinia 存储读取 token，若不存在再回退到 localStorage（防止页面刷新后 store 尚未初始化）
    const tokenFromStore = authStore?.token
    const tokenFallback = !tokenFromStore ? localStorage.getItem('token') : null
    const token = tokenFromStore || tokenFallback
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }

    // #region agent log - debug 403 errors
    // 临时禁用以避免并发请求过多导致的资源不足错误
    /*
    fetch('http://127.0.0.1:7242/ingest/7e32c3d8-dbf7-4484-bfbf-15dbd94df646', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        sessionId: 'debug-session',
        runId: 'debug_403_errors',
        hypothesisId: 'auth_token_validation',
        location: 'admin-frontend/src/api/config.ts:16',
        message: 'API request interceptor - checking auth state',
        data: {
          url: config.url,
          method: config.method,
          hasTokenFromStore: !!tokenFromStore,
          hasTokenFallback: !!tokenFallback,
          hasToken: !!token,
          userRoles: authStore?.userRoles || [],
          userPermissions: authStore?.userPermissions || [],
          isSuperAdmin: authStore?.isSuperAdmin || false,
          username: authStore?.user?.username || null
        },
        timestamp: Date.now()
      })
    }).catch(() => {});
    */
    // #endregion

    // 临时调试：打印请求的 Authorization header，便于定位 403 问题
    try {
      // eslint-disable-next-line no-console
      console.debug('[API] Request:', config.method, config.url, 'Authorization=', config.headers?.Authorization)
    } catch (e) {
      // ignore
    }
    return config
  },
  (error) => {
    return Promise.reject(error)
  }
)

// 响应拦截器
api.interceptors.response.use(
  (response: AxiosResponse) => {
    // #region agent log - debug 403 errors
    // 临时禁用以避免并发请求过多导致的资源不足错误
    /*
    fetch('http://127.0.0.1:7242/ingest/7e32c3d8-dbf7-4484-bfbf-15dbd94df646', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        sessionId: 'debug-session',
        runId: 'debug_403_errors',
        hypothesisId: 'api_response_success',
        location: 'admin-frontend/src/api/config.ts:41',
        message: 'API response success',
        data: {
          url: response.config.url,
          method: response.config.method,
          status: response.status,
          hasTokenInResponse: !!(response as any)?.data?.token
        },
        timestamp: Date.now()
      })
    }).catch(() => {});
    */
    // #endregion

    try {
      const authStore = useAuthStore()
      // 如果后端在响应体中返回新的 token，则保存为最新 token（如登录、刷新接口）
      const maybeToken = (response as any)?.data?.token
      if (maybeToken) {
        authStore.setToken(maybeToken)
        // eslint-disable-next-line no-console
        console.debug('[API] Saved new token from response')
      }
    } catch (e) {
      // ignore
    }
    return response
  },
  (error: AxiosError) => {
    // #region agent log - debug 403 errors
    // 临时禁用以避免并发请求过多导致的资源不足错误
    /*
    fetch('http://127.0.0.1:7242/ingest/7e32c3d8-dbf7-4484-bfbf-15dbd94df646', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        sessionId: 'debug-session',
        runId: 'debug_403_errors',
        hypothesisId: 'api_response_error',
        location: 'admin-frontend/src/api/config.ts:56',
        message: 'API response error',
        data: {
          url: error.config?.url,
          method: error.config?.method,
          status: error.response?.status,
          statusText: error.response?.statusText,
          errorMessage: error.message,
          is403Error: error.response?.status === 403,
          is401Error: error.response?.status === 401
        },
        timestamp: Date.now()
      })
    }).catch(() => {});
    */
    // #endregion

    if (error.response?.status === 401) {
      // Token过期或无效，清除认证状态并跳转到登录页
      const authStore = useAuthStore()
      authStore.logout()
      router.push('/login')
    }
    return Promise.reject(error)
  }
)

export default api