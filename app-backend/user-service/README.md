# 用户服务 (User Service)

用户管理微服务，提供用户注册、登录、信息管理等核心功能。

## 📋 服务概述

- **服务名称**: user-service
- **技术栈**: Kotlin + Spring Boot + MySQL + Redis + JWT
- **端口**: 8081
- **功能**: 用户注册登录、用户信息管理、JWT认证、文件上传

## 🏗️ 核心功能

### 1. 用户注册与登录
- 用户名/邮箱/手机号注册
- JWT Token认证
- 密码bcrypt加密
- 多设备登录支持

### 2. 用户信息管理
- 用户个人资料CRUD
- 头像上传到阿里云OSS
- 密码修改
- 用户设置管理

### 3. 安全认证
- JWT Token生成和验证
- 请求过滤器
- 用户权限控制

## 📁 目录结构

```
user-service/
├── src/main/kotlin/com/tiktok/user/
│   ├── config/                 # 配置类
│   │   ├── NacosServiceRegistrationConfig.kt  # Nacos服务注册
│   │   ├── SecurityConfig.kt   # 安全配置
│   │   └── WebConfig.kt        # Web配置
│   ├── controller/             # 控制器层
│   │   └── UserController.kt   # 用户API接口
│   ├── dto/                    # 数据传输对象
│   │   └── UserDto.kt          # 用户DTO
│   ├── entity/                 # 实体类
│   │   └── User.kt             # 用户实体
│   ├── repository/             # 数据访问层
│   │   └── UserRepository.kt   # 用户仓库
│   ├── security/               # 安全相关
│   │   ├── JwtAuthenticationFilter.kt    # JWT过滤器
│   │   └── JwtAuthenticationToken.kt     # JWT Token
│   ├── service/                # 业务逻辑层
│   │   ├── UserService.kt      # 用户服务
│   │   ├── OssService.kt       # OSS文件服务
│   │   └── SmsVerificationService.kt     # 短信验证服务
│   └── UserServiceApplication.kt         # 启动类
├── src/main/resources/         # 资源文件
│   ├── application.yml         # 应用配置
│   ├── application-local.yml   # 本地配置
│   └── bootstrap.yml           # 启动配置
├── Dockerfile                  # Docker构建
├── pom.xml                     # Maven配置
└── README.md                   # 说明文档
```

## 🔧 核心实现

### 用户注册流程
```kotlin
@PostMapping("/register")
fun register(@RequestBody request: RegisterRequest): ApiResponse<UserDto> {
    // 1. 验证参数
    validateRegisterRequest(request)

    // 2. 检查用户名/邮箱/手机号是否已存在
    checkUserExists(request.username, request.email, request.phone)

    // 3. 创建用户
    val user = createUser(request)

    // 4. 生成JWT Token
    val token = jwtUtils.generateToken(user.id)

    return ApiResponse.success(UserDto.fromEntity(user), token)
}
```

### JWT认证过滤器
```kotlin
class JwtAuthenticationFilter : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        // 1. 从请求头获取Token
        val token = getTokenFromRequest(request)

        // 2. 验证Token
        if (token != null && jwtUtils.validateToken(token)) {
            val userId = jwtUtils.getUserIdFromToken(token)
            val authentication = createAuthentication(userId)
            SecurityContextHolder.getContext().authentication = authentication
        }

        filterChain.doFilter(request, response)
    }
}
```

### OSS文件上传
```kotlin
class OssService {
    fun uploadFile(file: MultipartFile, path: String): String {
        // 1. 生成文件路径
        val fileName = generateFileName(file.originalFilename)
        val objectName = "$path/$fileName"

        // 2. 上传到OSS
        val putObjectRequest = PutObjectRequest(bucketName, objectName, file.inputStream)
        ossClient.putObject(putObjectRequest)

        // 3. 返回访问URL
        return "https://$bucketName.oss-cn-guangzhou.aliyuncs.com/$objectName"
    }
}
```

## 🔗 API接口

### 用户注册
```
POST /api/v1/users/register
Content-Type: application/json

{
  "username": "string",
  "password": "string",
  "email": "string",
  "phone": "string",
  "nickname": "string"
}
```

### 用户登录
```
POST /api/v1/users/login
Content-Type: application/json

{
  "username": "string",
  "password": "string"
}
```

### 获取用户信息
```
GET /api/v1/users/profile
Authorization: Bearer {token}
```

### 更新用户信息
```
PUT /api/v1/users/profile
Authorization: Bearer {token}
Content-Type: application/json

{
  "nickname": "string",
  "avatar": "string",
  "gender": 1,
  "birthday": "1990-01-01",
  "signature": "string"
}
```

## 🗃️ 数据模型

### User实体
```kotlin
@Entity
@Table(name = "users")
data class User(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(unique = true, nullable = false)
    val username: String,

    @Column(nullable = false)
    val password: String,

    @Column(unique = true)
    val email: String? = null,

    @Column(unique = true, nullable = false)
    val phone: String,

    val nickname: String? = null,
    val avatar: String? = null,
    val gender: Int = 0, // 0-未知, 1-男, 2-女
    val birthday: LocalDate? = null,
    val signature: String? = null,

    val followCount: Long = 0,
    val followerCount: Long = 0,
    val videoCount: Long = 0,
    val likeCount: Long = 0,

    val status: Int = 1, // 0-禁用, 1-正常, 2-待审核, 3-已注销

    val createdAt: LocalDateTime = LocalDateTime.now(),
    val updatedAt: LocalDateTime = LocalDateTime.now()
)
```

## 🔐 安全配置

### JWT配置
```yaml
jwt:
  secret: "your-secret-key"
  expiration: 86400000  # 24小时
  refresh-expiration: 604800000  # 7天
```

### OSS配置
```yaml
oss:
  endpoint: "https://oss-cn-guangzhou.aliyuncs.com"
  access-key-id: "your-access-key-id"
  access-key-secret: "your-access-key-secret"
  bucket-name: "tiktok-production-bucket"
```

## 🚀 部署运行

### 本地开发
```bash
# 启动MySQL和Redis
docker-compose up -d mysql redis

# 运行服务
./gradlew bootRun
```

### Docker部署
```bash
# 构建镜像
docker build -t tiktok/user-service .

# 运行容器
docker run -p 8081:8081 tiktok/user-service
```

### Kubernetes部署
```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: user-service
spec:
  replicas: 3
  selector:
    matchLabels:
      app: user-service
  template:
    metadata:
      labels:
        app: user-service
    spec:
      containers:
      - name: user-service
        image: tiktok/user-service:latest
        ports:
        - containerPort: 8081
        env:
        - name: SPRING_PROFILES_ACTIVE
          value: "prod"
```

## 📊 性能监控

### 关键指标
- **QPS**: 请求处理能力
- **响应时间**: API响应延迟
- **错误率**: 请求失败比例
- **资源使用**: CPU/内存使用率

### 健康检查
```
GET /actuator/health
GET /actuator/metrics
```

## 🔍 日志配置

### 日志级别
```yaml
logging:
  level:
    com.tiktok.user: DEBUG
    org.springframework.security: DEBUG
  pattern:
    console: "%d{yyyy-MM-dd HH:mm:ss} [%thread] %-5level %logger{36} - %msg%n"
```

### 日志轮转
```yaml
logback:
  rollingpolicy:
    max-file-size: 100MB
    max-history: 30
    total-size-cap: 1GB
```
