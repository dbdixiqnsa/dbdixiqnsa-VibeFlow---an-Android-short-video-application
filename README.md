# VibeFlow 短视频平台

一个功能完整的仿 TikTok 短视频平台，包含移动端 App、商家后台和管理员后台三大系统。App 后端采用 Spring Cloud 微服务架构，商家后台与管理员后台各自为独立的前后端分离项目。

---

## 目录

- [项目概述](#项目概述)
- [系统架构](#系统架构)
- [技术栈总览](#技术栈总览)
- [子项目详解](#子项目详解)
  - [移动端 Android App](#移动端-android-app)
  - [App 后端微服务](#app-后端微服务)
  - [商家后台](#商家后台)
  - [管理员后台](#管理员后台)
- [数据库设计](#数据库设计)
- [基础设施与运维](#基础设施与运维)
- [快速开始](#快速开始)
- [部署指南](#部署指南)
- [项目结构](#项目结构)
- [许可证与免责声明](#许可证与免责声明)
- [联系方式](#联系方式)

---

## 项目概述

本项目是一个完整的短视频社交电商平台，涵盖内容消费、社交互动、电商购物和 AI 智能助手等核心功能。系统由以下三大子系统组成：

| 子系统 | 说明 | 架构模式 |
|--------|------|----------|
| **移动端 App** | 面向 C 端用户的短视频社交电商应用（Android） | 客户端 → API Gateway → 微服务 |
| **商家后台** | 面向 B 端商家的店铺管理后台 | 独立前后端分离项目 |
| **管理员后台** | 面向平台运营人员的管理后台 | 独立前后端分离项目 |

### 核心功能一览

- **短视频**：视频上传（分片/断点续传）、全屏滑动播放、搜索、审核
- **社交互动**：关注/粉丝、点赞/收藏/评论、实时 WebSocket 聊天
- **电商购物**：商品管理、购物车、订单、支付（支付宝）、优惠券、退款
- **AI 助手**：基于通义千问的智能购物助手"芝士"，支持商品推荐和加购
- **推荐系统**：XDeepFM 个性化推荐 + 双塔召回 + 协同过滤
- **后台管理**：RBAC 权限系统、视频审核、敏感词过滤、用户限流

---

## 系统架构

```
┌─────────────────────────────────────────────────────────────────┐
│                        Android 移动端 App                        │
└──────────────────────────┬──────────────────────────────────────┘
                           │ HTTP / WebSocket
                           ▼
┌─────────────────────────────────────────────────────────────────┐
│                     API Gateway (Spring Cloud Gateway)           │
│                         Port: 8080                              │
└────┬──────┬──────┬──────┬──────┬──────┬──────┬─────────────────┘
     │      │      │      │      │      │      │
     ▼      ▼      ▼      ▼      ▼      ▼      ▼
┌────────┐┌────────┐┌────────┐┌────────┐┌────────┐┌────────┐┌────────┐
│ User   ││Interact││ Chat   ││ Mall   ││  AI    ││Recommend││Common  │
│Service ││Service ││Service ││Service ││Service ││Service ││ Module │
│ :8081  ││ :8083  ││ :8084  ││ :8090  ││ :8092  ││ :8085  ││ (共享) │
│Kotlin  ││Kotlin  ││Kotlin  ││Kotlin  ││Kotlin  ││  Go    ││Kotlin  │
└────────┘└────────┘└────────┘└────────┘└────────┘└────────┘└────────┘
     │         │         │         │         │         │
     └─────────┴─────────┴─────────┴─────────┴─────────┘
                         │
              ┌──────────┴──────────┐
              │  Nacos 服务注册/配置  │
              └──────────┬──────────┘
                         │
    ┌────────┬───────────┼───────────┬────────┐
    │        │           │           │        │
    ▼        ▼           ▼           ▼        ▼
┌────────┐┌────────┐┌────────┐┌────────┐┌────────┐
│ MySQL  ││ Redis  ││  ES    ││ Kafka  ││ OSS    │
│ :3307  ││ :6379  ││ :9200  ││ :9092  ││阿里云  │
└────────┘└────────┘└────────┘└────────┘└────────┘

┌──────────────────────┐    ┌──────────────────────┐
│    商家后台 (独立)     │    │   管理员后台 (独立)    │
│  Frontend :5173      │    │  Frontend :3000      │
│  Backend  :8087      │    │  Backend  :8088      │
│  Vue3 + Spring Boot  │    │  Vue3 + Spring Boot  │
└──────────────────────┘    └──────────────────────┘
         │                           │
         └───────────┬───────────────┘
                     ▼
              ┌──────────────┐
              │   MySQL 8.0  │
              │  tiktok_db   │
              └──────────────┘
```

---

## 技术栈总览

### App 后端微服务

| 技术 | 版本 | 用途 |
|------|------|------|
| Kotlin | 1.9.10 | 主要开发语言（6 个服务） |
| Go | 1.21 | 推荐服务开发语言 |
| Spring Boot | 2.7.18 | 微服务基础框架 |
| Spring Cloud | 2021.0.5 | 微服务治理 |
| Spring Cloud Alibaba | 2021.0.5.0 | Nacos 注册/配置中心 |
| Spring Cloud Gateway | - | API 网关（WebFlux 响应式） |
| Spring AI | - | AI 购物助手集成 |
| Spring Security + JWT | - | 认证鉴权 |
| JPA / Hibernate | - | ORM 框架 |
| OpenFeign | - | 服务间远程调用 |
| Kafka | - | 异步消息（关注计数重试等） |
| MySQL | 8.0 | 关系型数据库 |
| Redis | 7.0 | 缓存 / 会话 / 在线状态 |
| Elasticsearch | 8.11.1 | 全文搜索（IK 中文分词） |
| Nacos | v2.0.4 | 服务注册与配置中心 |
| 阿里云 OSS | - | 对象存储（图片/视频） |
| 通义千问 (Qwen) | - | LLM 大语言模型 |
| Prometheus + Grafana | - | 监控告警 |
| Maven | - | 构建工具 |

### Android 移动端

| 技术 | 用途 |
|------|------|
| Kotlin | 开发语言 |
| Android SDK 36 | 目标 SDK（minSdk 24） |
| ExoPlayer | 视频播放 |
| Glide | 图片加载 |
| OkHttp / Retrofit | 网络请求 |
| 腾讯地图 SDK | 位置/地址选择 |
| 支付宝 SDK | 支付集成 |
| MVVM | 架构模式 |

### 商家后台

| 层级 | 技术 |
|------|------|
| 前端框架 | Vue 3.3 + Composition API |
| 构建工具 | Vite 5 |
| UI 组件库 | Element Plus 2 |
| 图表 | ECharts 6 |
| HTTP 客户端 | Axios |
| 后端框架 | Spring Boot 3.1.4 |
| 安全框架 | Spring Security + JWT |
| ORM | JPA / Hibernate |
| 对象存储 | 阿里云 OSS |

### 管理员后台

| 层级 | 技术 |
|------|------|
| 前端框架 | Vue 3.3 + Composition API |
| 构建工具 | Vite 5 |
| UI 组件库 | Ant Design Vue 4 |
| 图表 | ECharts 6 + Chart.js |
| CSS 框架 | TailwindCSS |
| 状态管理 | Pinia |
| 后端框架 | Spring Boot 3.1.4 |
| 安全框架 | Spring Security + JWT |
| ORM | JPA / Hibernate |
| 搜索 | Elasticsearch |
| 对象存储 | 阿里云 OSS |
| 系统监控 | OSHI |

---

## 子项目详解

### 移动端 Android App

完整的短视频社交电商 Android 客户端，包含 60+ 个 Activity，覆盖视频观看、社交互动、电商购物和 AI 助手等全部功能。

**核心功能模块：**

| 模块 | 功能 |
|------|------|
| 用户认证 | 注册/登录、账号找回、短信验证 |
| 视频播放 | 全屏滑动播放、评论互动、点赞收藏 |
| 视频上传 | 视频选择/录制、分片上传、断点续传 |
| 个人中心 | 个人资料编辑、作品/收藏/点赞列表、观看历史 |
| 社交关系 | 关注/粉丝、互关检测、好友列表、黑名单 |
| 实时聊天 | WebSocket 即时通讯、在线状态、已读回执 |
| 电商购物 | 商品浏览、SKU 选择、购物车、下单结算 |
| 支付 | 支付宝集成、订单管理 |
| 优惠系统 | 优惠券领取、优惠券大厅、下单选券 |
| 退款售后 | 退款申请、退款状态跟踪 |
| 商家入驻 | 开店申请、创作者中心、排行榜 |
| AI 助手 | "芝士"智能购物助手对话 |
| 搜索 | 视频搜索、用户搜索、热搜 |
| 地址管理 | 地址列表、地图选址、省市区选择 |

---

### App 后端微服务

采用 Spring Cloud 微服务架构，包含 7 个业务服务 + 1 个 API 网关 + 1 个公共模块，通过 Nacos 实现服务注册与配置管理。

#### 1. API Gateway（端口 8080）

基于 Spring Cloud Gateway 的响应式 API 网关，负责请求路由、负载均衡和跨域处理。

**路由规则：**

| 路径前缀 | 目标服务 |
|----------|----------|
| `/api/v1/users/**` | user-service |
| `/api/v1/videos/**` | user-service |
| `/api/v1/videos/{id}/comments` | recommend-service |
| `/api/v1/message-page/**` | interact-service |
| `/api/v1/users/*/follow**` | interact-service |
| `/api/v1/chat/**`、`/api/v1/ws/chat/**` | chat-service |
| `/api/v1/mall/**` | mall-service |
| `/api/v1/ai/**` | ai-service |
| `/api/v1/recommend/**`、`/api/v1/tags` | recommend-service |
| `/api/v1/behavior/**`、`/api/v1/coldstart/**` | recommend-service |
| `/api/v1/search/**` | recommend-service |

#### 2. User Service 用户服务（端口 8081）

**职责**：用户管理、视频管理、搜索、内容审核、地址管理

**核心功能：**
- 用户注册/登录（JWT + BCrypt）
- 个人资料管理（头像、昵称、签名等）
- 视频上传（简单上传 + 分片上传，最大 200MB）
- 视频审核流程（待审核 → 通过/拒绝）
- Elasticsearch 视频搜索（IK 中文分词）
- ES 数据同步调度器（全量每日凌晨 2 点，增量每 10 分钟）
- 敏感词过滤
- 用户举报处理
- 地址管理
- 通过 Feign 调用 Chat Service 和 Interact Service

**核心实体**：User, Video, VideoAudit, VideoTag, VideoWatch, VideoBehavior, Comment, Favorite, Like, Report, BlacklistEntity, SensitiveWord, Address, ProcessedEvent

#### 3. Interact Service 互动服务（端口 8083）

**职责**：关注关系、消息页数据、分享

**核心功能：**
- 关注/取关
- 粉丝列表、关注列表、互关列表
- 关注状态变更事件（Spring Event）
- 异步计数更新（Kafka 消息队列）
- 失败计数重试消费者（Kafka 重试机制）
- 分享链接生成与解析

**核心实体**：Follow

**技术亮点**：使用 Kafka 实现关注计数的异步更新与重试机制，保证高并发场景下数据最终一致性。

#### 4. Chat Service 聊天服务（端口 8084）

**职责**：实时聊天、在线状态、WebSocket 通讯

**核心功能：**
- WebSocket 实时聊天（`/ws/chat`）
- 心跳检测（30 秒）
- 正在输入提示
- 已读回执
- 在线/离线/离开状态管理
- 会话管理（未读计数、最后一条消息）
- 新消息/新会话/状态变更事件通知

**核心实体**：Message, ChatSession, ChatStatus, OnlineStatus, Follow, Blacklist

**技术亮点**：基于 WebSocket 的全双工实时通讯，支持心跳保活、输入提示、已读回执等完整聊天功能。

#### 5. Mall Service 电商服务（端口 8090）

**职责**：商品、订单、支付、购物车、优惠券、退款、店铺申请

**核心功能：**
- 商品管理（多 SKU、多图片、评价）
- 购物车（加购、修改数量、删除）
- 订单创建（购物车结算 / 直接购买）
- 支付集成（支付宝）
- 优惠券系统（领取、使用、优惠券大厅）
- 退款系统（部分退款/全额退款、自动审批任务）
- 店铺申请流程
- 商品推荐
- 文件上传（阿里云 OSS）

**核心实体**：Product, ProductSku, ProductImage, ProductReview, Category, Cart, CartItem, Order, OrderItem, OrderMerchant, Payment, Coupon, UserCoupon, Inventory, RefundRequest, RefundItem, RefundAutoApproveJob, Store, ShopApplication

**技术亮点**：完整的电商闭环，从商品浏览到下单支付到退款售后，支持多 SKU 和库存管理。

#### 6. AI Service AI 服务（端口 8092）

**职责**：AI 智能购物助手

**核心功能：**
- 智能购物助手"芝士"（基于 Spring AI + 通义千问）
- Function Calling 能力：AI 可调用商城接口完成商品搜索、推荐、加购
- 会话管理（多轮对话、历史记录）
- 商品数据同步（定时从 Mall Service 同步到 Elasticsearch）

**核心实体**：AiChatSession, AiChatMessage, Product, ProductDocument

**技术亮点**：通过 Spring AI 的 Function Calling 机制，AI 助手可自主调用商城 API 实现商品搜索、推荐和加购操作，实现真正的 AI 驱动购物体验。

#### 7. Recommend Service 推荐服务（端口 8085，Go 语言）

**职责**：个性化视频推荐、行为记录、视频搜索

**核心功能：**
- XDeepFM 个性化推荐
- 双塔召回模型（用户向量 + 视频向量）
- 协同过滤（用户相似度）
- 标签推荐
- 热门视频推荐
- 关注流推荐
- 冷启动处理
- 行为追踪（观看、点赞、收藏、分享、评论）
- 视频搜索（Elasticsearch）
- 热搜词
- 评论管理
- 分享链接

**技术框架**：Gin 1.9.1 + Nacos SDK + Prometheus

**技术亮点**：采用 Go 语言实现高性能推荐服务，支持多路召回 + 深度学习排序的完整推荐链路，包括冷启动策略。

#### 8. Common 公共模块

**职责**：跨服务共享的工具类和配置

**包含**：
- `JwtUtils` — JWT 令牌工具
- `ApiResponse` — 统一 API 响应封装
- `GlobalExceptionHandler` — 全局异常处理
- `Exceptions` — 自定义异常定义
- `NacosConfig` — Nacos 配置加载

---

### 商家后台

面向商家的独立管理后台，商家可在此管理店铺信息、商品、订单和查看交易流水。

**后端**（端口 8087）| Spring Boot 3.1.4 + Spring Security + JPA + 阿里云 OSS

**前端**（开发端口 5173）| Vue 3 + Vite 5 + Element Plus + ECharts

**功能模块：**

| 模块 | 功能说明 |
|------|----------|
| 认证登录 | JWT Token 认证，需为活跃店铺的关联用户 |
| 数据看板 | 销售概览、关键指标统计 |
| 店铺管理 | 店铺信息查看与编辑 |
| 商品分类 | 分类列表、新增分类、删除空分类、商品数量统计 |
| 商品管理 | 商品 CRUD、图片上传（OSS）、上下架、分类筛选 |
| 订单管理 | 订单列表查看与状态管理 |
| 退款处理 | 退款申请审核与处理 |
| 交易流水 | 交易记录查询、销售额统计、日期范围筛选 |
| 客户聊天 | 客户消息列表与对话详情 |

**登录条件**：用户必须在 `users` 表中存在，且对应的 `stores` 记录状态为 `ACTIVE`。

---

### 管理员后台

面向平台运营人员的管理后台，提供全平台管控能力，包含完整的 RBAC 权限系统。

**后端**（端口 8088）| Spring Boot 3.1.4 + Spring Security + JPA + Elasticsearch + OSHI

**前端**（开发端口 3000）| Vue 3 + Vite 5 + Ant Design Vue 4 + ECharts + Chart.js + TailwindCSS + Pinia

**功能模块：**

| 模块 | 功能说明 | 权限标识 |
|------|----------|----------|
| 数据看板 | 全平台统计（用户数、视频数、互动数、订单数、店铺数、系统状态） | `system.view` |
| 视频管理 | 视频列表查看 | `video.view` |
| 视频审核 | 待审核列表、审批/驳回、批量审核、审核统计 | `video.view` |
| 视频标签 | 标签管理 | `video.view` |
| 用户管理 | 用户列表、封禁/解封、速率限制 | `system.view` |
| 店铺管理 | 店铺列表与状态管理 | `merchant.view` |
| 商品管理 | 商品列表与审核 | `system.view` |
| 商品分类 | 分类管理 | `system.view` |
| 开店申请 | 商家入驻申请审核 | `merchant.view` |
| 优惠券管理 | 优惠券创建与管理 | `system.view` |
| 举报处理 | 用户举报记录管理 | `report.view` |
| 敏感词管理 | 敏感词添加与过滤 | `system.view` |
| 用户限流 | API 速率限制配置 | `system.view` |
| 权限管理 | RBAC 权限定义管理 | — |
| 角色管理 | 角色创建与权限分配 | — |
| 管理员用户 | 管理员账号管理 | — |

**RBAC 权限系统**：完整的基于角色的访问控制，支持自定义角色和权限分配，前端路由守卫实现按钮级权限控制。

---

## 数据库设计

数据库名：`tiktok_db`（MySQL 8.0），共 40+ 张数据表。

### 核心数据表分类

**用户与认证：**

| 表名 | 说明 |
|------|------|
| `users` | 用户账号（用户名、密码、手机号、昵称、头像、关注/粉丝/视频/点赞数等） |
| `user_profiles` | 扩展画像（兴趣标签、冷启动标签、用户类型） |

**视频系统：**

| 表名 | 说明 |
|------|------|
| `videos` | 视频元数据（标题、封面、URL、时长、标签、审核状态、推荐权重、热度分等） |
| `video_audits` | 审核记录（审核人、结果、拒绝原因） |
| `video_tags` | 标签定义（标签名、分类、使用量、热度等级） |
| `user_video_tags` | 用户-视频-标签关联（权重） |
| `video_watches` | 观看历史 |
| `video_behaviors` | 行为追踪（观看、点赞、收藏、分享、评论，含时长、进度、来源） |
| `video_recommend_scores` | 推荐评分（基础分、质量分、互动分、新鲜度、最终分、排名） |
| `video_vectors` | 视频嵌入向量（双塔召回） |
| `user_vectors` | 用户嵌入向量（双塔召回） |

**社交互动：**

| 表名 | 说明 |
|------|------|
| `follows` | 关注关系 |
| `likes` | 视频点赞 |
| `comments` | 评论（支持嵌套回复：parent_id, reply_to_user_id） |
| `favorites` | 收藏 |
| `reports` | 用户举报 |
| `blacklist` | 黑名单 |

**聊天系统：**

| 表名 | 说明 |
|------|------|
| `messages` | 聊天消息（发送者、接收者、内容、类型、已读状态） |
| `chat_sessions` | 会话元数据（最后消息、未读数） |
| `online_status` | 在线/离线/离开状态 |
| `chat_status` | 聊天状态追踪 |

**电商系统：**

| 表名 | 说明 |
|------|------|
| `products` | 商品信息 |
| `product_skus` | 商品 SKU 变体 |
| `product_images` | 商品图片 |
| `product_reviews` | 商品评价 |
| `categories` / `bk_product_categories` | 商品分类 |
| `stores` | 店铺信息 |
| `shop_applications` / `shop_application_documents` | 开店申请及材料 |
| `bk_shop_application_status_history` | 申请状态变更历史 |
| `cart` / `cart_items` | 购物车 |
| `orders` / `order_items` / `order_merchants` | 订单及明细 |
| `payments` | 支付记录 |
| `coupons` / `user_coupons` | 优惠券 |
| `inventory` | 库存管理 |
| `refund_requests` / `refund_items` / `refund_auto_approve_jobs` | 退款 |
| `addresses` | 收货地址 |
| `store_bk_category_mapping` | 店铺分类映射 |

**管理后台：**

| 表名 | 说明 |
|------|------|
| `bk_admin_users` | 管理员账号 |
| `bk_roles` | 角色定义 |
| `bk_permissions` | 权限定义 |
| `bk_role_permissions` | 角色-权限关联 |
| `bk_user_roles` | 用户-角色关联 |
| `sensitive_words` | 敏感词库 |
| `user_rate_limits` | 用户限流配置 |
| `live_rooms` | 直播间（预留） |

**推荐系统：**

| 表名 | 说明 |
|------|------|
| `cold_start_recommends` | 冷启动推荐数据 |
| `recommend_cache` | 推荐缓存（按用户+类型缓存视频 ID 列表） |
| `user_similarity` | 用户相似度（协同过滤） |

---

## 基础设施与运维

### 容器化部署（Docker Compose）

项目提供了完整的 Docker Compose 编排文件：

**`app-backend/docker-compose.yml`** — 微服务全栈：

| 服务 | 端口 | 说明 |
|------|------|------|
| MySQL 8.0 | 3307 | 数据库 |
| Redis 7.0 Alpine | 6379 | 缓存 |
| Elasticsearch 8.11.1 | 9200 | 搜索引擎（含 IK 分词插件） |
| Nacos v2.0.4 | 8848/9848/9849 | 注册/配置中心 |
| Kafka (KRaft) | 9092 | 消息队列 |
| Prometheus | 9090 | 指标采集 |
| Grafana | 3000 | 监控面板 |
| 7 个微服务 | 8080-8092 | 业务服务 |

**`docker-compose.admin.yml`** — 管理后台栈：

| 服务 | 端口 | 说明 |
|------|------|------|
| MySQL 8.0 | 3307 | 数据库 |
| admin-backend | 8088 | 管理后台后端 |
| admin-frontend (Nginx) | 3000 | 管理后台前端 |

### 监控体系

- **Prometheus**：采集各微服务、MySQL、Redis、Elasticsearch 指标
- **Grafana**：可视化监控面板
- **Nginx 反向代理**：限流、安全头、WebSocket 升级、Gzip 压缩、负载均衡

### 服务间通信

| 方式 | 用途 |
|------|------|
| OpenFeign | 同步 REST 调用（如 User → Chat, Interact → User） |
| Kafka | 异步消息（关注计数更新与重试） |
| Nacos | 服务发现与配置管理 |
| `X-Internal-Token` 请求头 | 服务间内部认证 |

### 云服务依赖

| 服务 | 用途 |
|------|------|
| 阿里云 OSS | 文件/图片/视频存储 |
| 阿里云 DashScope (通义千问) | AI 大模型推理 |

---

## 快速开始

### 环境要求

| 工具 | 版本要求 |
|------|----------|
| JDK | 17+ |
| Go | 1.21+ |
| Node.js | 18+ |
| MySQL | 8.0+ |
| Redis | 7.0+ |
| Elasticsearch | 8.11+ |
| Maven | 3.6+ |
| Android Studio | 最新稳定版 |
| Docker & Docker Compose | 最新版 |

### 1. 克隆项目

```bash
git clone <repository-url>
cd tiktok-20251022-V1
```

### 2. 初始化数据库

```bash
# 创建数据库
mysql -u root -p -e "CREATE DATABASE tiktok_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 导入数据（使用完整的备份文件）
mysql -u root -p tiktok_db < database/tiktok_db_full_backup_20260305.sql

# 或执行迁移脚本
mysql -u root -p tiktok_db < database/migration/V20260301_video_system.sql
```

### 3. 启动基础设施（Docker Compose）

```bash
cd app-backend

# 启动 MySQL、Redis、ES、Nacos、Kafka、Prometheus、Grafana
docker-compose up -d
```

### 4. 启动 App 后端微服务

```bash
# 方式一：Docker Compose 一键启动全部微服务
cd app-backend
docker-compose up -d

# 方式二：本地开发，逐个启动
cd app-backend

# 启动各服务（需先确保 Nacos、MySQL、Redis、ES 已运行）
cd user-service && mvn spring-boot:run       # 端口 8081
cd interact-service && mvn spring-boot:run    # 端口 8083
cd chat-service && mvn spring-boot:run        # 端口 8084
cd mall-service && mvn spring-boot:run        # 端口 8090
cd ai-service && mvn spring-boot:run          # 端口 8092
cd api-gateway && mvn spring-boot:run         # 端口 8080

# 启动推荐服务（Go）
cd recommend-service && go run cmd/main.go    # 端口 8085
```

### 5. 启动商家后台

```bash
# 后端
cd merchant_backend
# 编辑 src/main/resources/application.yml 配置数据库
mvn spring-boot:run                           # 端口 8087

# 前端
cd merchant_frontend
npm install
echo "VITE_API_BASE_URL=http://localhost:8087" > .env
npm run dev                                   # 端口 5173
```

### 6. 启动管理员后台

```bash
# 后端
cd admin-backend
# 编辑 src/main/resources/application.yml 配置数据库和 ES
mvn spring-boot:run                           # 端口 8088

# 前端
cd admin-frontend
npm install
echo "VITE_API_BASE_URL=http://localhost:8088" > .env
npm run dev                                   # 端口 3000
```

### 7. 启动 Android App

1. 使用 Android Studio 打开 `android-app/` 目录
2. 配置 API 地址（修改 `BuildConfig` 或相关配置类中的 Base URL）
3. 连接 Android 设备或启动模拟器
4. 编译并运行

---

## 部署指南

### 生产环境部署

#### App 后端微服务

```bash
# 编译打包
cd app-backend
mvn clean package -DskipTests

# Go 推荐服务
cd recommend-service
go build -o recommend-service cmd/main.go

# 使用 Docker Compose 部署
docker-compose -f docker-compose.prod.yml up -d
```

#### 商家后台

```bash
# 后端
cd merchant_backend
mvn clean package -DskipTests
java -jar target/merchant-backend-0.0.1-SNAPSHOT.jar

# 前端
cd merchant_frontend
npm run build
# 将 dist/ 目录部署到 Nginx
```

#### 管理员后台

```bash
# 使用 Docker Compose
docker-compose -f docker-compose.admin.yml up -d

# 或手动部署
cd admin-backend
mvn clean package -DskipTests
java -jar target/admin-backend-0.0.1-SNAPSHOT.jar

cd admin-frontend
npm run build
# 将 dist/ 目录部署到 Nginx
```

### Docker 部署

每个服务均提供了 Dockerfile：

| Dockerfile 位置 | 说明 |
|-----------------|------|
| `app-backend/user-service/Dockerfile` | 用户服务 |
| `app-backend/interact-service/Dockerfile` | 互动服务 |
| `app-backend/chat-service/Dockerfile` | 聊天服务 |
| `app-backend/mall-service/Dockerfile` | 电商服务 |
| `app-backend/ai-service/Dockerfile` | AI 服务 |
| `app-backend/api-gateway/Dockerfile` | API 网关 |
| `app-backend/recommend-service/Dockerfile` | 推荐服务 |
| `admin-backend/Dockerfile` | 管理后台后端 |
| `admin-frontend/Dockerfile` | 管理后台前端（多阶段：Node 构建 + Nginx 运行） |

---

## 项目结构

```
tiktok-20251022-V1/
│
├── android-app/                        # Android 移动端
│   ├── app/src/main/java/com/tiktok/android_app/
│   │   ├── activities/                    # 60+ Activity
│   │   ├── adapters/                      # 30+ RecyclerView Adapter
│   │   ├── fragments/                     # Fragment（首页、商城、消息等）
│   │   ├── models/                        # 数据模型
│   │   ├── network/                       # API 接口定义
│   │   ├── utils/                         # 工具类
│   │   └── alipay/                        # 支付宝 SDK 集成
│   └── build.gradle.kts                   # Gradle 构建配置
│
├── app-backend/                         # App 后端微服务
│   ├── api-gateway/                       # API 网关（Spring Cloud Gateway）
│   │   └── src/main/kotlin/.../gateway/
│   ├── user-service/                      # 用户服务（Kotlin + Spring Boot）
│   │   └── src/main/kotlin/.../user/
│   │       ├── controller/                # 用户/视频/地址/审核/举报控制器
│   │       ├── service/                   # 业务逻辑层
│   │       ├── entity/                    # JPA 实体
│   │       ├── repository/                # 数据访问层
│   │       ├── dto/                       # 数据传输对象
│   │       ├── feign/                     # Feign 远程调用客户端
│   │       └── scheduler/                 # ES 同步调度器
│   ├── interact-service/                  # 互动服务（Kotlin + Kafka）
│   │   └── src/main/kotlin/.../interact/
│   ├── chat-service/                      # 聊天服务（Kotlin + WebSocket）
│   │   └── src/main/kotlin/.../chat/
│   │       └── websocket/                 # WebSocket 处理器
│   ├── mall-service/                      # 电商服务（Kotlin）
│   │   └── src/main/kotlin/.../mall/
│   ├── ai-service/                        # AI 服务（Kotlin + Spring AI）
│   │   └── src/main/kotlin/.../ai/
│   │       └── function/                  # Function Calling 定义
│   ├── recommend-service/                 # 推荐服务（Go + Gin）
│   │   ├── cmd/main.go                    # 入口
│   │   ├── internal/                      # 内部包
│   │   └── api/                           # API 路由
│   ├── common/                            # 公共模块（JWT、异常、响应封装）
│   │   └── src/main/kotlin/.../common/
│   ├── monitoring/                        # 监控配置
│   │   ├── prometheus/prometheus.yml
│   │   ├── grafana/
│   │   └── nginx/nginx.conf
│   ├── docker-compose.yml                 # 开发环境编排
│   └── docker-compose.prod.yml            # 生产环境编排
│
├── merchant_backend/                    # 商家后台后端
│   └── src/main/java/com/tiktok/merchant/
│       ├── controller/                    # API 控制器
│       ├── service/                       # 业务逻辑
│       ├── entity/                        # JPA 实体
│       ├── repository/                    # 数据访问
│       └── config/                        # 安全与CORS配置
│
├── merchant_frontend/                   # 商家后台前端
│   └── src/
│       ├── api/                           # API 封装
│       ├── views/                         # 页面组件
│       ├── router/                        # 路由配置
│       └── components/                    # 通用组件
│
├── admin-backend/                       # 管理员后台后端
│   └── src/main/java/com/tiktok/admin/
│       ├── controller/                    # 17 个 API 控制器
│       ├── service/                       # 业务逻辑
│       ├── entity/                        # 30+ JPA 实体
│       ├── repository/                    # 数据访问
│       └── config/                        # 安全/RBAC配置
│
├── admin-frontend/                      # 管理员后台前端
│   └── src/
│       ├── api/                           # 15+ API 模块
│       ├── views/                         # 页面组件
│       ├── components/                    # 14 个通用组件
│       ├── stores/                        # Pinia 状态管理
│       └── router/                        # 路由与权限守卫
│
├── database/                            # 数据库脚本
│   ├── migration/                         # 增量迁移脚本
│   │   └── V20260301_video_system.sql
│   └── tiktok_db_full_backup_20260305.sql # 完整备份
│
├── docker-compose.admin.yml             # 管理后台编排
├── .gitignore
└── README.md
```

---

## 服务端口一览

| 服务 | 端口 | 说明 |
|------|------|------|
| API Gateway | 8080 | 统一入口 |
| User Service | 8081 | 用户/视频服务 |
| Interact Service | 8083 | 互动服务 |
| Chat Service | 8084 | 聊天服务 |
| Recommend Service | 8085 | 推荐服务 |
| Merchant Backend | 8087 | 商家后台后端 |
| Admin Backend | 8088 | 管理员后台后端 |
| Mall Service | 8090 | 电商服务 |
| AI Service | 8092 | AI 助手服务 |
| MySQL | 3307 | 数据库 |
| Redis | 6379 | 缓存 |
| Elasticsearch | 9200 | 搜索引擎 |
| Nacos | 8848 | 注册/配置中心 |
| Kafka | 9092 | 消息队列 |
| Prometheus | 9090 | 指标采集 |
| Grafana | 3000 | 监控面板 |

---

## 许可证与免责声明

本项目 UI 样式模仿抖音 App，**仅供学习、研究与交流使用**，**严禁用于任何商业用途**。

### 许可条款

- 允许：个人学习、学术研究、技术交流、代码参考
- 禁止：商业使用、商业分发、用于盈利目的的任何形式

### 免责声明

- 本项目与抖音/TikTok/字节跳动无任何关联，所有商标及 UI 设计归原权利人所有
- 因不当使用本项目造成的任何法律纠纷，由使用者自行承担全部责任

---

**最后更新**: 2026-06-25
**版本**: v1.0.0

---

## 联系方式

如有任何疑问，请联系：

- QQ：1652855974
- 微信：Lgy2873551074
