# 商家后台前端 (Merchant Frontend)

基于 Vue 3 + Element Plus 的商家后台管理界面，提供直观的店铺管理、商品管理和数据统计功能。

## 技术栈

- **框架**: Vue 3 (Composition API)
- **构建工具**: Vite
- **UI 组件库**: Element Plus
- **路由**: Vue Router 4
- **HTTP 客户端**: Axios
- **样式**: CSS Variables + Element Plus 主题

## 功能特性

- ✅ 响应式登录界面
- ✅ JWT 自动认证和 Token 管理
- ✅ 路由守卫（未登录自动跳转）
- ✅ 店铺信息管理
- ✅ 商品分类管理
- ✅ 商品管理（列表、创建、编辑、下架）
- ✅ 店铺流水查看和统计
- ✅ 现代化的管理界面设计

## 快速开始

### 1. 环境准备

- Node.js 18+
- npm 或 yarn

### 2. 安装依赖

```bash
cd merchant_frontend
npm install
```

### 3. 环境配置

创建 `.env` 文件：

```env
# 后端API地址
VITE_API_BASE_URL=http://localhost:8087

# 应用标题
VITE_APP_TITLE=商家后台
```

### 4. 运行开发服务器

```bash
npm run dev
```

应用将在 `http://localhost:5173` 启动。

### 5. 构建生产版本

```bash
npm run build
```

## 项目结构

```
merchant_frontend/
├── public/                          # 静态资源
├── src/
│   ├── api/                         # API 接口封装
│   │   ├── auth.ts                  # 认证相关接口
│   │   ├── category.ts              # 分类管理接口
│   │   ├── product.ts               # 商品管理接口
│   │   └── transaction.ts           # 流水查询接口
│   ├── components/                  # 公共组件（可扩展）
│   ├── router/                      # 路由配置
│   │   └── index.ts                 # 路由定义和守卫
│   ├── views/                       # 页面组件
│   │   ├── Login.vue                # 登录页
│   │   ├── Dashboard.vue            # 主布局页
│   │   ├── StoreInfo.vue            # 店铺信息
│   │   ├── Categories.vue           # 分类管理
│   │   ├── Products.vue             # 商品管理
│   │   └── Transactions.vue         # 流水查询
│   ├── App.vue                      # 根组件
│   └── main.ts                      # 应用入口
├── index.html                       # HTML 模板
├── vite.config.ts                   # Vite 配置
├── package.json                     # 项目配置
└── README.md                        # 项目文档
```

## 页面说明

### 登录页 (/login)
- 用户名密码登录
- JWT Token 自动存储
- 登录成功后跳转到仪表板

### 仪表板 (/dashboard)
- 侧边栏导航菜单
- 顶部店铺状态显示
- 主内容区域显示子页面
- 退出登录功能

### 店铺信息 (/store)
- 查看店铺基本信息
- 编辑店铺名称
- 显示店铺状态和创建时间

### 商品分类 (/categories)
- 查看所有分类
- 添加新分类
- 删除空分类（无商品的分类）
- 显示每个分类的商品数量

### 商品管理 (/products)
- 商品列表（支持分页）
- 按分类筛选
- 按标题关键词搜索
- 查看商品详情
- 创建新商品
- 编辑商品信息
- 下架商品

### 流水查询 (/transactions)
- 统计卡片（销售额、订单数、客单价）
- 交易流水列表
- 按日期范围筛选
- 分页显示

## API 集成

### 认证处理
- 自动在请求头添加 `Authorization: Bearer <token>`
- 401 错误自动清除 Token 并跳转登录页
- Token 存储在 localStorage 中

### 请求拦截器
```typescript
// src/api/auth.ts
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('merchant_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})
```

### 响应拦截器
```typescript
api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('merchant_token')
      window.location.href = '/login'
    }
    return Promise.reject(error)
  }
)
```

## 样式定制

### 主题变量
```css
:root {
  --el-color-primary: #1890ff;
  --el-color-success: #52c41a;
  --el-color-warning: #faad14;
  --el-color-danger: #ff4d4f;
  --el-color-info: #13c2c2;
}
```

### 全局样式
- Element Plus 组件样式覆盖
- 响应式布局支持
- 现代化设计风格

## 开发指南

### 添加新页面

1. 在 `src/views/` 创建 Vue 组件
2. 在 `src/router/index.ts` 添加路由配置
3. 在 `src/api/` 添加对应的 API 接口（如果需要）
4. 在 `Dashboard.vue` 的侧边栏菜单中添加导航项

### 添加新 API 接口

1. 在 `src/api/` 创建新的接口文件
2. 使用已配置的 axios 实例
3. 遵循 RESTful 设计原则

```typescript
// src/api/newFeature.ts
import api from './auth'

export const newFeatureApi = {
  getData: async (params?: any) => {
    const response = await api.get('/api/new-feature', { params })
    return response.data
  },

  createData: async (data: any) => {
    const response = await api.post('/api/new-feature', data)
    return response.data
  }
}
```

### 组件开发

- 使用 Vue 3 Composition API
- 遵循 Element Plus 组件规范
- 保持代码整洁和可维护性

## 部署说明

### Nginx 配置示例

```nginx
server {
    listen 80;
    server_name merchant.example.com;
    root /path/to/dist;
    index index.html;

    location / {
        try_files $uri $uri/ /index.html;
    }

    location /api/ {
        proxy_pass http://localhost:8087;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

### Docker 部署

```dockerfile
FROM nginx:alpine
COPY dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/nginx.conf
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
```

## 浏览器兼容性

- Chrome 90+
- Firefox 88+
- Safari 14+
- Edge 90+

## 常见问题

### Q: 页面刷新后需要重新登录？
A: JWT Token 存储在 localStorage 中，刷新页面不会丢失登录状态。

### Q: 如何修改界面样式？
A: 可以通过修改 `src/App.vue` 中的全局样式或覆盖 Element Plus 主题变量。

### Q: API 请求失败怎么办？
A: 检查后端服务是否正常运行，以及 `.env` 文件中的 `VITE_API_BASE_URL` 配置是否正确。

### Q: 如何添加新的管理功能？
A: 参考现有页面的实现模式，添加相应的路由、API 接口和页面组件。

## 更新日志

### v1.0.0 (2025-01-19)
- ✅ 初始版本发布
- ✅ 基础登录认证功能
- ✅ 店铺信息管理
- ✅ 商品分类管理
- ✅ 商品管理功能
- ✅ 流水查询和统计
- ✅ 响应式界面设计