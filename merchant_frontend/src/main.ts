import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/dist/locale/zh-cn.mjs'
import 'element-plus/dist/index.css'
import { chatApi } from './api/chat'

const app = createApp(App)
app.use(router)
app.use(ElementPlus, {
  locale: zhCn,
})
app.mount('#app')

// Start persistent chat websocket for merchant users if a token is present.
try {
  const token = localStorage.getItem('merchant_token')
  if (token) {
    chatApi.startPersistentSocket(token)
  }
} catch (e) {
  console.error('Failed to start persistent chat websocket', e)
}