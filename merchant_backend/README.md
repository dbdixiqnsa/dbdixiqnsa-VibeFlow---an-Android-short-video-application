# 商家后台后端 (Merchant Backend)

基于 Spring Boot 的商家后台微服务，提供商家登录、店铺管理、商品管理等功能。

## 技术栈

- **框架**: Spring Boot 3.x
- **安全**: Spring Security + JWT
- **数据库**: MySQL 8.0+
- **ORM**: Spring Data JPA
- **构建**: Maven

## 功能特性

- ✅ JWT 身份认证（基于 bcrypt 密码验证）
- ✅ 登录时校验店铺状态（stores 表）
- ✅ 店铺信息管理（查看/编辑）
- ✅ 商品分类管理（增删改查）
- ✅ 商品管理（CRUD，支持分页/筛选）
- ✅ 店铺流水查询（订单/交易记录）
- ✅ RESTful API 设计

## 快速开始

### 1. 环境准备

- JDK 17+
- MySQL 8.0+
- Maven 3.6+

### 2. 数据库配置

确保 MySQL 中已存在 `tiktok_db` 数据库（参见根目录 `tiktok_database.sql`）。

### 3. 配置文件

编辑 `src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/tiktok_db
    username: your_username
    password: your_password
    driver-class-name: com.mysql.cj.jdbc.Driver

  jpa:
    hibernate:
      ddl-auto: validate
    show-sql: false
    properties:
      hibernate:
        dialect: org.hibernate.dialect.MySQL8Dialect

app:
  jwt:
    secret: your-jwt-secret-key-here-change-in-production
    expiration-ms: 86400000  # 24小时
```

### 4. 运行项目

```bash
# 编译
mvn clean compile

# 运行
mvn spring-boot:run
```

服务将在 `http://localhost:8087` 启动。

## API 文档

### 认证接口

#### POST /api/auth/login
商家登录接口。

**请求体**:
```json
{
  "username": "merchant_username",
  "password": "merchant_password"
}
```

**响应**:
```json
{
  "token": "jwt_token_here",
  "store": {
    "id": 1,
    "name": "店铺名称",
    "status": "ACTIVE"
  }
}
```

### 店铺管理

#### GET /api/store
获取店铺信息（需要 JWT）

#### PUT /api/store
更新店铺信息（需要 JWT）

### 商品分类

#### GET /api/categories
获取所有分类（需要 JWT）

#### POST /api/categories
添加新分类（需要 JWT）

#### DELETE /api/categories/{name}
删除分类（需要 JWT）

### 商品管理

#### GET /api/products
获取商品列表（支持分页和筛选，需要 JWT）

查询参数：
- `page`: 页码（从0开始）
- `size`: 每页大小
- `category`: 分类筛选
- `keyword`: 标题关键词搜索

#### POST /api/products
创建商品（需要 JWT）

#### GET /api/products/{id}
获取商品详情（需要 JWT）

#### PUT /api/products/{id}
更新商品（需要 JWT）

#### DELETE /api/products/{id}
下架商品（需要 JWT）

### 流水查询

#### GET /api/transactions
获取交易流水（需要 JWT）

查询参数：
- `startDate`: 开始日期 (YYYY-MM-DD)
- `endDate`: 结束日期 (YYYY-MM-DD)
- `page`: 页码
- `size`: 每页大小

#### GET /api/transactions/summary
获取流水统计摘要（需要 JWT）

## 安全说明

- 所有业务接口都需要有效的 JWT token
- JWT token 在请求头中传递：`Authorization: Bearer <token>`
- 登录时会验证用户密码（bcrypt）和店铺存在性
- Token 过期时间默认为24小时

## 开发说明

### 项目结构

```
merchant_backend/
├── src/main/java/com/tiktok/merchant/
│   ├── MerchantApplication.java          # 启动类
│   ├── config/                          # 配置类
│   │   ├── SecurityConfig.java          # Spring Security 配置
│   │   └── JwtUtil.java                 # JWT 工具类
│   ├── controller/                      # 控制器
│   │   ├── AuthController.java          # 认证接口
│   │   ├── StoreController.java         # 店铺管理
│   │   ├── CategoryController.java      # 分类管理
│   │   ├── ProductController.java       # 商品管理
│   │   └── TransactionController.java   # 流水查询
│   ├── entity/                          # JPA 实体
│   ├── repository/                      # 数据访问层
│   └── service/                         # 业务逻辑层（可选）
├── src/main/resources/
│   └── application.yml                  # 应用配置
└── pom.xml                              # Maven 配置
```

### 数据库依赖

该服务依赖 `tiktok_db` 数据库中的以下表：
- `users` - 用户基础信息
- `stores` - 店铺信息
- `products` - 商品信息
- `product_skus` - 商品SKU
- `product_images` - 商品图片
- `orders` - 订单信息
- `order_items` - 订单项
- `payments` - 支付记录

## 部署说明

### JAR 包构建

```bash
mvn clean package -DskipTests
```

### Docker 构建

```dockerfile
FROM openjdk:17-jdk-slim
COPY target/merchant-backend-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app.jar"]
```

### 生产配置

1. 修改 `application.yml` 中的数据库连接信息
2. 设置强密码的 JWT secret
3. 配置合适的 JWT 过期时间
4. 启用 HTTPS（生产环境）
5. 配置日志级别和输出

## 常见问题

### Q: 登录时提示"店铺未创建或未通过审批"
A: 确保用户在 `stores` 表中有对应记录，且状态为 `ACTIVE`。

### Q: Token 过期怎么办？
A: 前端会自动处理401错误并重定向到登录页，请重新登录。

### Q: 如何添加新功能？
A: 参考现有控制器的实现模式，添加新的 Controller、Entity 和 Repository。