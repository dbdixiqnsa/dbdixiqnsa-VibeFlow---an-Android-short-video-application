// 主入口，初始化 Vue 应用
import { createApp } from 'vue'
import { createPinia } from 'pinia'
import router from './router'
import App from './App.vue'
import './styles.css'
import './styles/tokens.css'

// 引入 Ant Design Vue
import Antd from 'ant-design-vue'
import 'ant-design-vue/dist/reset.css'
// 引入 Element Plus（用于分页组件等）
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
// Element Plus 中文语言包
import zhCn from 'element-plus/es/locale/lang/zh-cn'

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.use(Antd)
// 注册 Element Plus 并设置为中文
app.use(ElementPlus, { locale: zhCn })
app.mount('#app')

