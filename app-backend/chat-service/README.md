# 聊天服务 (Chat Service)

基于WebSocket的实时聊天微服务，提供全双工通信功能。

## 📋 服务概述

- **服务名称**: chat-service
- **技术栈**: Kotlin + Spring Boot + WebSocket + MySQL + Redis
- **端口**: 8084
- **功能**: 实时聊天、在线状态、消息推送

## 🏗️ 核心功能

### 1. 实时聊天
- WebSocket全双工通信
- 消息实时推送
- 正在输入状态指示
- 已读回执

### 2. 消息管理
- 消息发送和接收
- 历史消息查询
- 未读消息统计
- 消息已读标记

### 3. 在线状态管理
- 用户在线状态跟踪
- 实时状态广播
- 超时自动离线

### 4. 聊天会话
- 会话列表管理
- 未读消息计数
- 最后消息缓存

## 📁 目录结构

```
chat-service/
├── src/main/kotlin/com/tiktok/chat/
│   ├── config/                    # 配置类
│   │   └── WebSocketConfig.kt     # WebSocket配置
│   ├── controller/                # 控制器层
│   │   └── ChatController.kt      # 聊天接口
│   ├── dto/                       # 数据传输对象
│   │   ├── MessageDto.kt         # 消息DTO
│   │   └── WebSocketMessage.kt   # WebSocket消息
│   ├── entity/                    # 实体类
│   │   ├── Message.kt            # 消息实体
│   │   ├── ChatSession.kt        # 会话实体
│   │   └── OnlineStatus.kt       # 在线状态实体
│   ├── repository/                # 数据访问层
│   │   ├── MessageRepository.kt     # 消息仓库
│   │   ├── ChatSessionRepository.kt # 会话仓库
│   │   └── OnlineStatusRepository.kt # 状态仓库
│   ├── service/                   # 业务逻辑层
│   │   ├── MessageService.kt         # 消息服务
│   │   ├── WebSocketService.kt       # WebSocket服务
│   │   ├── ChatSessionService.kt     # 会话服务
│   │   └── OnlineStatusService.kt    # 在线状态服务
│   ├── websocket/                 # WebSocket处理器
│   │   └── ChatWebSocketHandler.kt  # WebSocket处理器
│   └── ChatServiceApplication.kt   # 启动类
├── src/main/resources/
│   └── application.yml            # 应用配置
├── Dockerfile                     # Docker构建
├── pom.xml                        # Maven配置
└── README.md
```

## 🔧 核心实现

### WebSocket通信架构

```
客户端 <---WebSocket---> ChatWebSocketHandler <---> WebSocketService
                                      |
                                      v
MessageService <---> Repository <---> Database
                                      ^
                                      |
OnlineStatusService <---------------> Redis
```

### WebSocket配置

#### 1. Spring Boot WebSocket配置
```kotlin
@Configuration
@EnableWebSocket
open class WebSocketConfig(
    private val chatWebSocketHandler: ChatWebSocketHandler,
    @Value("\${websocket.allowed-origins:*}")
    private val allowedOrigins: String
) : WebSocketConfigurer {

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        registry.addHandler(chatWebSocketHandler, "/ws/chat")
            .setAllowedOrigins(allowedOrigins)
            .withSockJS() // 支持SockJS降级
    }

    @Bean
    open fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .authorizeRequests { authz ->
                authz
                    .antMatchers("/actuator/**").permitAll()
                    .antMatchers("/ws/**").permitAll() // WebSocket端点允许所有请求
                    .antMatchers("/api/v1/chat/**").permitAll()
                    .anyRequest().permitAll()
            }
            .httpBasic { it.disable() }

        return http.build()
    }
}
```

#### 2. WebSocket处理器
```kotlin
@Component
open class ChatWebSocketHandler(
    private val webSocketService: WebSocketService,
    private val messageService: MessageService,
    private val objectMapper: ObjectMapper
) : TextWebSocketHandler() {

    override fun afterConnectionEstablished(session: WebSocketSession) {
        val userId = extractUserId(session)
        if (userId != null) {
            webSocketService.addUserSession(userId, session)
            sendMessage(session, WebSocketResponse.success(mapOf("message" to "Connected successfully")))
        } else {
            session.close(CloseStatus.BAD_DATA.withReason("Authentication failed"))
        }
    }

    override fun handleTextMessage(session: WebSocketSession, message: TextMessage) {
        try {
            val userId = sessionAuthMap[session.id] ?: return
            val webSocketMessage = objectMapper.readValue(message.payload, WebSocketMessage::class.java)

            when (webSocketMessage) {
                is ChatMessage -> handleChatMessage(userId, webSocketMessage, session)
                is TypingMessage -> handleTypingMessage(userId, webSocketMessage)
                is ReadMessage -> handleReadMessage(userId, webSocketMessage)
                is HeartbeatMessage -> handleHeartbeatMessage(userId, session)
            }
        } catch (e: Exception) {
            sendError(session, "MESSAGE_PROCESS_ERROR", "Failed to process message: ${e.message}")
        }
    }
}
```

### Nginx反向代理配置

#### 1. HTTP到HTTPS重定向
```nginx
# /etc/nginx/sites-available/serviceapp.com.cn
server {
    listen 80;
    server_name serviceapp.com.cn www.serviceapp.com.cn;
    return 301 https://$server_name$request_uri;
}
```

#### 2. HTTPS反向代理配置
```nginx
server {
    listen 443 ssl http2;
    server_name serviceapp.com.cn www.serviceapp.com.cn;

    # SSL证书配置
    ssl_certificate /path/to/your/certificate.pem;
    ssl_certificate_key /path/to/your/private.key;

    # SSL安全配置
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_ciphers ECDHE-RSA-AES128-GCM-SHA256:ECDHE-RSA-AES256-GCM-SHA384;
    ssl_prefer_server_ciphers off;

    # WebSocket代理配置
    location /ws/ {
        proxy_pass http://127.0.0.1:8086;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;

        # WebSocket超时设置
        proxy_read_timeout 86400;
        proxy_send_timeout 86400;
    }

    # HTTP API代理配置
    location /api/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # 其他请求代理到chat-service
    location / {
        proxy_pass http://127.0.0.1:8086;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

#### 3. 启用Nginx配置
```bash
# 创建符号链接
sudo ln -s /etc/nginx/sites-available/serviceapp.com.cn /etc/nginx/sites-enabled/

# 测试配置
sudo nginx -t

# 重启Nginx
sudo systemctl restart nginx
```

### SSL证书配置

#### 1. 证书获取方式
- **免费证书**: Let's Encrypt (推荐)
- **商业证书**: DigiCert, GlobalSign等
- **自签名证书**: 仅用于开发测试

#### 2. Let's Encrypt证书配置
```bash
# 安装Certbot
sudo apt install certbot python3-certbot-nginx

# 获取证书
sudo certbot --nginx -d serviceapp.com.cn -d www.serviceapp.com.cn

# 设置自动续期
sudo crontab -e
# 添加以下行：
# 0 12 * * * /usr/bin/certbot renew --quiet
```

#### 3. 证书文件位置
- **证书文件**: `/etc/letsencrypt/live/serviceapp.com.cn/fullchain.pem`
- **私钥文件**: `/etc/letsencrypt/live/serviceapp.com.cn/privkey.pem`

#### 4. SSL测试
```bash
# 测试SSL证书
openssl s_client -connect serviceapp.com.cn:443 -servername serviceapp.com.cn

# 测试WebSocket连接
curl -I https://serviceapp.com.cn/api/v1/actuator/health
```

### FRP内网穿透配置

#### 1. 服务端配置 (frps.ini)
```ini
[common]
bind_port = 7000
dashboard_port = 7500
dashboard_user = admin
dashboard_pwd = password

# 允许的端口范围
allow_ports = 3307,6379,9200,9300,8848,9848,9849,8080,8081,8082,8083,8084,8085,8086,9092,2181,9090,3000
```

#### 2. 客户端配置 (frpc.toml)
```toml
# FRP客户端配置
serverAddr = "your-server-ip"
serverPort = 7000
auth.token = "your-token"

[[proxies]]
name = "chat-service"
type = "https"
localIP = "127.0.0.1"
localPort = 8086
customDomains = ["serviceapp.com.cn", "www.serviceapp.com.cn"]
transport.useEncryption = true
transport.useCompression = false
```

#### 3. 启动FRP
```bash
# 启动服务端
./frps -c frps.ini

# 启动客户端
./frpc -c frpc.toml
```

### Android客户端配置

#### 1. WebSocket连接配置
```kotlin
class WebSocketClientManager(
    private val baseUrl: String = "wss://serviceapp.com.cn/ws/chat",
    private val objectMapper: ObjectMapper = ObjectMapper()
) {
    // WebSocket连接逻辑
}
```

#### 2. HTTP API配置
```kotlin
object ApiClient {
    private const val BASE_URL = "https://serviceapp.com.cn/api/v1/"
    // HTTP客户端配置
}
```

### 消息类型

```kotlin
sealed class WebSocketMessage {
    data class ChatMessage(...) : WebSocketMessage()       // 聊天消息
    data class TypingMessage(...) : WebSocketMessage()    // 正在输入
    data class ReadMessage(...) : WebSocketMessage()      // 已读回执
    data class OnlineStatusMessage(...) : WebSocketMessage() // 在线状态
    data class HeartbeatMessage(...) : WebSocketMessage() // 心跳
}
```

### 数据库设计

#### messages表
```sql
CREATE TABLE messages (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    sender_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    message_type INT DEFAULT 1,
    is_read BOOLEAN DEFAULT FALSE,
    read_at DATETIME,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_sender_time (sender_id, created_at),
    INDEX idx_receiver_time (receiver_id, created_at),
    INDEX idx_conversation (sender_id, receiver_id, created_at)
);
```

#### chat_sessions表
```sql
CREATE TABLE chat_sessions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user1_id BIGINT NOT NULL,
    user2_id BIGINT NOT NULL,
    last_message_id BIGINT,
    last_message_content TEXT,
    last_message_time DATETIME,
    unread_count_user1 INT DEFAULT 0,
    unread_count_user2 INT DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_session_users (user1_id, user2_id),
    INDEX idx_user_sessions (user1_id, last_message_time DESC),
    INDEX idx_user_sessions (user2_id, last_message_time DESC)
);
```

#### online_status表
```sql
CREATE TABLE online_status (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL UNIQUE,
    status ENUM('ONLINE', 'OFFLINE', 'AWAY') NOT NULL,
    last_seen DATETIME NOT NULL,
    device_info VARCHAR(255),
    client_version VARCHAR(50),
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_user_status (user_id),
    INDEX idx_status_time (status, last_seen DESC)
);
```

## 🚀 API接口

### HTTP接口

#### 发送消息
```
POST /api/v1/chat/messages
Content-Type: application/json

{
  "senderId": 123,
  "receiverId": 456,
  "content": "Hello!",
  "messageType": 1
}
```

#### 获取对话历史
```
GET /api/v1/chat/conversations/{userId1}/{userId2}?page=0&size=20
```

#### 标记消息已读
```
POST /api/v1/chat/messages/read?userId=123
Content-Type: application/json

[1, 2, 3, 4, 5]
```

#### 获取未读消息
```
GET /api/v1/chat/messages/unread/{userId}
```

#### 获取会话列表
```
GET /api/v1/chat/sessions/{userId}?page=0&size=20
```

#### 获取在线状态
```
GET /api/v1/chat/online-status/{userId}
```

### WebSocket接口

#### 连接WebSocket
```
ws://localhost:8084/ws/chat?userId=123
```

#### 发送聊天消息
```json
{
  "type": "chat",
  "messageId": 0,
  "senderId": 123,
  "receiverId": 456,
  "content": "Hello!",
  "messageType": 1,
  "timestamp": "2024-01-12T10:00:00"
}
```

#### 发送正在输入状态
```json
{
  "type": "typing",
  "senderId": 123,
  "receiverId": 456,
  "isTyping": true,
  "timestamp": "2024-01-12T10:00:00"
}
```

#### 发送已读回执
```json
{
  "type": "read",
  "readerId": 123,
  "senderId": 456,
  "messageIds": [1, 2, 3],
  "timestamp": "2024-01-12T10:00:00"
}
```

#### 发送心跳
```json
{
  "type": "heartbeat",
  "userId": 123,
  "timestamp": "2024-01-12T10:00:00"
}
```

## ⚡ 性能优化

### 缓存策略
- **在线状态缓存**: Redis缓存，TTL 1小时
- **会话信息缓存**: Redis缓存，TTL 30分钟
- **消息缓存**: Redis缓存最新消息，TTL 2小时

### 数据库优化
- **分表策略**: 按月份分表存储历史消息
- **读写分离**: 读请求使用从库，写请求使用主库
- **索引优化**: 复合索引支持快速查询

### WebSocket优化
- **连接池**: 复用WebSocket连接
- **心跳检测**: 30秒心跳间隔，自动断开超时连接
- **消息压缩**: 对大消息进行压缩传输
- **负载均衡**: 支持多实例部署

## 🔒 安全考虑

### 认证与授权
- JWT Token认证
- 用户身份验证
- 消息发送权限检查

### 数据安全
- 消息内容加密存储
- 敏感信息脱敏
- XSS防护

### 连接安全
- WSS协议支持 (WebSocket over SSL/TLS)
- JWT Token认证 (可选)
- 连接超时控制
- 恶意连接防护
- 消息大小限制
- 连接频率限制

### WebSocket安全配置

#### 1. 生产环境安全配置
```kotlin
@Configuration
@EnableWebSecurity
open class WebSocketSecurityConfig {

    @Bean
    open fun webSocketSecurityFilter(): WebSocketPolicy {
        return WebSocketPolicy.Builder()
            .maxTextMessageSize(8192)    // 最大文本消息8KB
            .maxBinaryMessageSize(16384) // 最大二进制消息16KB
            .maxFrameSize(32768)         // 最大帧大小32KB
            .maxMessageRate(100)         // 每秒最大消息数
            .build()
    }

    @Bean
    open fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .sessionManagement { session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            }
            .authorizeRequests { authz ->
                authz
                    .antMatchers("/actuator/**").permitAll()
                    .antMatchers("/ws/**").authenticated() // 生产环境需要认证
                    .antMatchers("/api/v1/chat/**").authenticated()
                    .anyRequest().denyAll()
            }
            .addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter::class.java)
            .httpBasic { it.disable() }

        return http.build()
    }
}
```

#### 2. WebSocket配置优化
```kotlin
@Configuration
@EnableWebSocket
open class WebSocketConfig(
    private val chatWebSocketHandler: ChatWebSocketHandler,
    private val webSocketPolicy: WebSocketPolicy
) : WebSocketConfigurer {

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        registry.addHandler(chatWebSocketHandler, "/ws/chat")
            .addInterceptors(webSocketAuthInterceptor())
            .setAllowedOrigins("https://serviceapp.com.cn") // 只允许特定域名
            .withSockJS()
            .setAllowedOriginPatterns("https://*.serviceapp.com.cn") // 支持子域名
    }

    @Bean
    open fun webSocketAuthInterceptor(): HandshakeInterceptor {
        return object : HandshakeInterceptor {
            override fun beforeHandshake(
                request: ServerHttpRequest,
                response: ServerHttpResponse,
                wsHandler: WebSocketHandler,
                attributes: MutableMap<String, Any>
            ): Boolean {
                // 从请求头获取token并验证
                val token = request.headers.getFirst("Authorization")
                if (token?.startsWith("Bearer ") == true) {
                    try {
                        val userId = jwtUtils.getUserIdFromToken(token.substring(7))
                        attributes["userId"] = userId
                        return true
                    } catch (e: Exception) {
                        return false
                    }
                }
                return false
            }

            override fun afterHandshake(
                request: ServerHttpRequest,
                response: ServerHttpResponse,
                wsHandler: WebSocketHandler,
                exception: Exception?
            ) {
                // 握手后的处理
            }
        }
    }
}
```

#### 3. 消息验证和过滤
```kotlin
@Component
open class WebSocketMessageFilter {

    fun validateMessage(message: WebSocketMessage): Boolean {
        return when (message) {
            is ChatMessage -> {
                message.content.isNotBlank() &&
                message.content.length <= 1000 && // 限制消息长度
                message.senderId > 0 &&
                message.receiverId > 0
            }
            is TypingMessage -> {
                message.senderId > 0 && message.receiverId > 0
            }
            else -> true
        }
    }

    fun sanitizeContent(content: String): String {
        // XSS防护和内容清理
        return content
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("'", "&#x27;")
    }
}
```

## 📊 监控指标

### 业务指标
- **在线用户数**: 实时在线用户统计
- **消息发送量**: 每分钟消息发送数量
- **WebSocket连接数**: 活跃连接数
- **消息投递成功率**: 消息送达率

### 性能指标
- **响应时间**: WebSocket消息处理时间
- **连接成功率**: WebSocket连接建立成功率
- **内存使用**: 服务内存消耗
- **CPU使用率**: 服务CPU占用

## 🔄 部署运行

### 环境要求
```yaml
# application.yml
server:
  port: 8086  # 注意：生产环境使用8086端口，通过Nginx反向代理

websocket:
  enabled: true
  endpoint: /ws/chat
  allowed-origins: "*"  # 生产环境应该设置为具体的域名
  heartbeat-interval: 30000

spring:
  datasource:
    url: jdbc:mysql://mysql:3306/tiktok_db
    username: root
    password: nacos
  redis:
    host: redis
    port: 6379

# JWT配置（如果启用认证）
jwt:
  secret: your-jwt-secret-key
  expiration: 86400

# SSL配置（如果直接启用HTTPS）
server:
  ssl:
    enabled: false  # 建议通过Nginx处理SSL
    key-store: classpath:keystore.p12
    key-store-password: password
    key-store-type: PKCS12
```

### Docker部署
```dockerfile
FROM openjdk:17-jre-slim
COPY target/chat-service-1.0.0-SNAPSHOT.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

### 集群部署
- 支持多实例水平扩展
- 通过Redis共享在线状态
- 使用Nginx负载均衡WebSocket连接

## 🚀 使用示例

### 客户端连接
```javascript
// 建立WebSocket连接
const ws = new WebSocket('ws://localhost:8084/ws/chat?userId=123');

// 监听消息
ws.onmessage = (event) => {
    const message = JSON.parse(event.data);
    console.log('Received:', message);
};

// 发送消息
ws.send(JSON.stringify({
    type: 'chat',
    senderId: 123,
    receiverId: 456,
    content: 'Hello!',
    messageType: 1
}));
```

### Android客户端集成
```kotlin
// 在ChatActivity中建立WebSocket连接
class ChatActivity : AppCompatActivity() {
    private lateinit var webSocketClient: WebSocketClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 建立WebSocket连接
        connectWebSocket()
    }

    override fun onDestroy() {
        super.onDestroy()
        // 断开WebSocket连接
        disconnectWebSocket()
    }

    private fun connectWebSocket() {
        val userId = getCurrentUserId()
        val uri = URI("ws://localhost:8084/ws/chat?userId=$userId")

        webSocketClient = object : WebSocketClient(uri) {
            override fun onOpen(handshakedata: ServerHandshake) {
                Log.d(TAG, "WebSocket connected")
            }

            override fun onMessage(message: String) {
                // 处理接收到的消息
                handleWebSocketMessage(message)
            }

            override fun onClose(code: Int, reason: String, remote: Boolean) {
                Log.d(TAG, "WebSocket closed")
            }

            override fun onError(ex: Exception) {
                Log.e(TAG, "WebSocket error", ex)
            }
        }
        webSocketClient.connect()
    }

    private fun disconnectWebSocket() {
        webSocketClient.close()
    }
}
```