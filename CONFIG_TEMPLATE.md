# 配置文件模板说明

本项目已将所有敏感信息替换为模板值，请在部署前根据实际情况配置。

## 📋 需要配置的敏感信息清单

### 1. 服务器IP地址
**占位符**: `YOUR_SERVER_IP`

**需要替换的文件**:
- `android-app/app/src/main/java/com/tiktok/android_app/network/ApiClient.kt`
- `android-app/app/src/main/java/com/tiktok/android_app/network/WebSocketClientManager.kt`
- `android-app/app/src/main/java/com/tiktok/android_app/ScanQrActivity.kt`
- `android-app/app/src/main/java/com/tiktok/android_app/ShopApplicationActivity.kt`
- `android-app/app/src/main/res/xml/network_security_config.xml`
- `merchant_backend/src/main/java/com/tiktok/merchant/config/SecurityConfig.java`
- `merchant_backend/src/main/java/com/tiktok/merchant/controller/ChatController.java`
- `merchant_frontend/src/api/chat.ts`
- `app-backend/env.prod.template`

**示例**: `123.45.67.89`

---

### 2. 阿里云百炼大模型 API Key
**占位符**: `your_api_key_here` 或 `${OPENAI_API_KEY}`

**需要配置的环境变量**:
- `OPENAI_API_KEY`: 百炼大模型的API密钥

**相关文件**:
- `app-backend/docker-compose.yml`
- `app-backend/ai-service/src/main/resources/application.yml`

**获取方式**: 访问 [阿里云百炼控制台](https://dashscope.console.aliyun.com/)

---

### 3. 阿里云OSS配置
**占位符**:
- `your_oss_access_key_id`
- `your_oss_access_key_secret`
- `your_bucket_name`
- `your_region`

**需要配置的环境变量**:
- `OSS_ACCESS_KEY_ID`: OSS访问密钥ID
- `OSS_ACCESS_KEY_SECRET`: OSS访问密钥密码
- `OSS_BUCKET_NAME`: OSS存储桶名称
- `OSS_REGION`: OSS区域（如：cn-guangzhou）
- `OSS_ENDPOINT`: OSS端点地址

**相关文件**:
- `app-backend/docker-compose.yml`
- `app-backend/user-service/src/main/resources/application.yml`
- `app-backend/mall-service/src/main/resources/application.yml`
- `app-backend/recommend-service/internal/config/config.go`
- `admin-backend/src/main/resources/application.yml`
- `merchant_backend/src/main/resources/application.yml`

**获取方式**: 访问 [阿里云OSS控制台](https://oss.console.aliyun.com/)

---

### 4. 数据库凭证
**占位符**:
- `your_db_username`
- `your_db_password`

**需要配置的环境变量**:
- `DB_USER` / `DB_USERNAME`: 数据库用户名
- `DB_PASSWORD`: 数据库密码
- `MYSQL_USER`: MySQL用户名
- `MYSQL_PASSWORD`: MySQL密码
- `MYSQL_ROOT_PASSWORD`: MySQL root密码

**相关文件**:
- `app-backend/docker-compose.yml`
- `app-backend/env.prod.template`
- `docker-compose.admin.yml`
- 各服务的 `application.yml` 文件

---

### 5. JWT密钥
**占位符**: `your_jwt_secret_key_here`

**需要配置的环境变量**:
- `JWT_SECRET`: JWT签名密钥
- `ADMIN_JWT_SECRET`: 管理后台JWT密钥
- `MERCHANT_JWT_SECRET`: 商家后台JWT密钥

**相关文件**:
- `app-backend/env.prod.template`
- `app-backend/mall-service/src/main/resources/application.yml`
- `app-backend/chat-service/src/main/resources/application.yml`
- `app-backend/user-service/src/main/resources/application.yml`
- `admin-backend/src/main/resources/application.yml`
- `admin-backend/src/main/java/com/tiktok/admin/config/JwtTokenUtil.java`
- `merchant_backend/src/main/resources/application.yml`
- `android-app/app/src/main/java/com/tiktok/android_app/utils/JwtUtils.kt`
- `app-backend/interact-service/src/main/kotlin/com/tiktok/interact/util/JwtUtils.kt`

**安全建议**: 使用至少32字符的随机字符串，可通过以下命令生成：
```bash
openssl rand -base64 32
```

---

### 6. 内部服务Token
**占位符**: `your_internal_token_here`

**需要配置的环境变量**:
- `INTERNAL_API_TOKEN`: 服务间调用的认证Token

**相关文件**:
- `app-backend/api-gateway/src/main/resources/application.yml`
- `app-backend/user-service/src/main/resources/application.yml`
- `app-backend/interact-service/src/main/resources/application.yml`

---

### 7. Redis配置
**需要配置的环境变量**:
- `REDIS_HOST`: Redis服务器地址
- `REDIS_PORT`: Redis端口
- `REDIS_PASSWORD`: Redis密码（如果有）

---

### 8. Nacos配置
**默认值**: 用户名 `nacos`，密码 `nacos`

**需要配置的环境变量**:
- `NACOS_SERVER_ADDR`: Nacos服务器地址
- `NACOS_USERNAME`: Nacos用户名
- `NACOS_PASSWORD`: Nacos密码

**生产环境建议**: 修改默认密码并启用认证

---

## 🚀 配置方式

### 方式1: 环境变量（推荐）

在部署环境中设置环境变量：

```bash
# 数据库配置
export DB_USER=your_db_user
export DB_PASSWORD=your_secure_password

# OSS配置
export OSS_ACCESS_KEY_ID=your_access_key_id
export OSS_ACCESS_KEY_SECRET=your_access_key_secret
export OSS_BUCKET_NAME=your_bucket_name
export OSS_REGION=cn-guangzhou

# JWT配置
export JWT_SECRET=$(openssl rand -base64 32)

# 百炼API
export OPENAI_API_KEY=your_dashscope_api_key
```

### 方式2: Docker Compose环境文件

创建 `.env` 文件（不要提交到Git）：

```env
# 数据库配置
DB_USER=your_db_user
DB_PASSWORD=your_secure_password
MYSQL_ROOT_PASSWORD=your_root_password

# OSS配置
OSS_ACCESS_KEY_ID=your_access_key_id
OSS_ACCESS_KEY_SECRET=your_access_key_secret
OSS_BUCKET_NAME=your_bucket_name
OSS_REGION=cn-guangzhou

# JWT配置
JWT_SECRET=your_jwt_secret_key

# API配置
OPENAI_API_KEY=your_dashscope_api_key

# 内部Token
INTERNAL_API_TOKEN=your_internal_token
```

### 方式3: Kubernetes Secrets

如果使用Kubernetes部署，使用Secrets管理敏感信息：

```yaml
apiVersion: v1
kind: Secret
metadata:
  name: tiktok-secrets
type: Opaque
data:
  db-password: <base64-encoded-password>
  jwt-secret: <base64-encoded-secret>
  oss-access-key: <base64-encoded-key>
```

---

## ⚠️ 安全注意事项

1. **永远不要**将真实的密钥、密码提交到Git仓库
2. **定期轮换**所有密钥和密码（建议每3-6个月）
3. **使用强密码**：至少16字符，包含大小写字母、数字、特殊字符
4. **启用双因素认证**：在阿里云等云服务商控制台启用2FA
5. **限制权限**：使用最小权限原则配置OSS、数据库等访问权限
6. **监控异常**：定期检查API使用量、数据库访问日志
7. **备份密钥**：安全地存储密钥备份，以防丢失

---

## 📝 检查清单

部署前请确认：

- [ ] 已替换所有 `YOUR_SERVER_IP` 为实际服务器IP
- [ ] 已配置数据库用户名和密码
- [ ] 已配置OSS相关凭证
- [ ] 已配置JWT密钥（使用强随机字符串）
- [ ] 已配置百炼大模型API Key
- [ ] 已修改Nacos默认密码
- [ ] `.env` 文件已添加到 `.gitignore`
- [ ] 已在云服务商控制台启用访问日志和监控

---

## 🔍 验证配置

启动服务后，检查以下端点确认配置正确：

```bash
# 检查服务健康状态
curl http://YOUR_SERVER_IP:8080/actuator/health

# 检查Nacos服务注册
curl http://YOUR_SERVER_IP:8848/nacos/v1/ns/service/list?pageNo=1&pageSize=10

# 检查数据库连接（需要JWT token）
curl -H "Authorization: Bearer YOUR_TOKEN" http://YOUR_SERVER_IP:8080/api/v1/users/profile
```

---

## 📞 技术支持

如有配置问题，请参考：
- [阿里云OSS文档](https://help.aliyun.com/product/31815.html)
- [百炼大模型文档](https://help.aliyun.com/zh/model-studio/)
- [Spring Boot配置文档](https://docs.spring.io/spring-boot/docs/current/reference/html/application-properties.html)
