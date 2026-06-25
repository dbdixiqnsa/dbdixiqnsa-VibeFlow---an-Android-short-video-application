# 互动服务 (Interact Service)

处理用户互动行为的微服务，包括点赞、评论、关注等核心社交功能。

**注意**: 聊天功能已迁移到独立的chat-service微服务。

## 📋 服务概述

- **服务名称**: interact-service
- **技术栈**: Kotlin + Spring Boot + MySQL + Redis
- **端口**: 8082
- **功能**: 点赞、评论、关注、用户关系查询

## 🏗️ 核心功能

### 1. 点赞管理
- 视频点赞/取消点赞
- 点赞数统计
- 用户点赞历史

### 2. 评论系统
- 发布评论和回复
- 评论点赞
- 评论列表分页
- 评论审核

### 3. 关注系统
- 关注/取消关注用户
- 粉丝列表管理
- 关注数统计

### 4. 用户关系查询
- 获取关注列表
- 获取粉丝列表
- 获取互关用户列表
- 用户关系数据统计

### 5. 互动统计
- 视频互动数据统计
- 用户互动数据统计
- 实时数据更新

## 📁 目录结构

```
interact-service/
├── src/main/kotlin/com/tiktok/interact/
│   ├── config/                    # 配置类
│   │   └── SecurityConfig.kt      # 安全配置
│   ├── controller/                # 控制器层
│   │   ├── LikeController.kt      # 点赞接口
│   │   ├── CommentController.kt   # 评论接口
│   │   └── FollowController.kt    # 关注接口
│   ├── dto/                       # 数据传输对象
│   │   ├── LikeDto.kt            # 点赞DTO
│   │   ├── CommentDto.kt         # 评论DTO
│   │   └── FollowDto.kt          # 关注DTO
│   ├── entity/                    # 实体类
│   │   ├── Like.kt               # 点赞实体
│   │   ├── Comment.kt            # 评论实体
│   │   └── Follow.kt             # 关注实体
│   ├── repository/                # 数据访问层
│   │   ├── LikeRepository.kt     # 点赞仓库
│   │   ├── CommentRepository.kt  # 评论仓库
│   │   └── FollowRepository.kt   # 关注仓库
│   ├── service/                   # 业务逻辑层
│   │   ├── LikeService.kt        # 点赞服务
│   │   ├── CommentService.kt     # 评论服务
│   │   ├── FollowService.kt      # 关注服务
│   │   └── InteractStatsService.kt # 统计服务
│   └── InteractServiceApplication.kt # 启动类
├── src/main/resources/
│   ├── application.yml            # 应用配置
│   └── bootstrap.yml              # 启动配置
├── Dockerfile                     # Docker构建
├── pom.xml                        # Maven配置
└── README.md                      # 说明文档
```

## 🔧 核心实现

### 点赞功能
```kotlin
@Service
class LikeService {
    @Transactional
    fun likeVideo(userId: Long, videoId: Long): LikeResult {
        // 1. 检查是否已点赞
        val existingLike = likeRepository.findByUserIdAndVideoId(userId, videoId)

        return if (existingLike != null) {
            // 取消点赞
            likeRepository.delete(existingLike)
            videoRepository.decrementLikeCount(videoId)
            LikeResult(action = "unlike", likeCount = getVideoLikeCount(videoId))
        } else {
            // 添加点赞
            val like = Like(userId = userId, videoId = videoId)
            likeRepository.save(like)
            videoRepository.incrementLikeCount(videoId)
            LikeResult(action = "like", likeCount = getVideoLikeCount(videoId))
        }
    }
}
```

### 评论系统
```kotlin
@Service
class CommentService {
    fun addComment(request: AddCommentRequest): CommentDto {
        // 1. 创建评论
        val comment = Comment(
            videoId = request.videoId,
            userId = request.userId,
            content = request.content,
            parentId = request.parentId,
            replyToUserId = request.replyToUserId
        )

        val savedComment = commentRepository.save(comment)

        // 2. 更新视频评论数
        videoRepository.incrementCommentCount(request.videoId)

        // 3. 如果是回复，更新父评论回复数
        if (request.parentId != null) {
            commentRepository.incrementReplyCount(request.parentId)
        }

        return CommentDto.fromEntity(savedComment)
    }
}
```

### 关注功能
```kotlin
@Service
class FollowService {
    @Transactional
    fun followUser(followerId: Long, followingId: Long): FollowResult {
        // 1. 检查是否已关注
        val existingFollow = followRepository.findByUserIdAndFollowUserId(followerId, followingId)

        if (existingFollow != null) {
            throw BusinessException("已经关注该用户")
        }

        // 2. 创建关注关系
        val follow = Follow(
            userId = followerId,
            followUserId = followingId
        )
        followRepository.save(follow)

        // 3. 更新关注数和粉丝数
        userRepository.incrementFollowCount(followerId)
        userRepository.incrementFollowerCount(followingId)

        return FollowResult(
            isFollowed = true,
            followCount = getUserFollowCount(followerId),
            followerCount = getUserFollowerCount(followingId)
        )
    }
}
```

## 🔗 API接口

### 点赞视频
```
POST /api/v1/videos/{videoId}/like
Authorization: Bearer {token}
Content-Type: application/json

{
  "action": "like"  // like 或 unlike
}
```

### 获取评论列表
```
GET /api/v1/videos/{videoId}/comments?page=1&page_size=20
Authorization: Bearer {token}
```

### 发布评论
```
POST /api/v1/videos/{videoId}/comments
Authorization: Bearer {token}
Content-Type: application/json

{
  "content": "评论内容",
  "parent_id": 123,        // 回复评论时填写
  "reply_to_user_id": 456  // 回复用户时填写
}
```

### 关注用户
```
POST /api/v1/users/{userId}/follow
Authorization: Bearer {token}
Content-Type: application/json

{
  "action": "follow"  // follow 或 unfollow
}
```

### 获取关注列表
```
GET /api/v1/users/{userId}/following?page=1&page_size=20
Authorization: Bearer {token}
```

### 获取消息页面数据
```
GET /api/v1/message-page/data/{userId}?limit=15
Authorization: Bearer {token}
```

### 获取粉丝列表
```
GET /api/v1/message-page/followers/{userId}?page=0&pageSize=20
Authorization: Bearer {token}
```

### 获取互关用户列表
```
GET /api/v1/message-page/mutual-follows/{userId}
Authorization: Bearer {token}
```

## 🗃️ 数据模型

### Like实体
```kotlin
@Entity
@Table(name = "likes")
data class Like(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false)
    val userId: Long,

    @Column(nullable = false)
    val videoId: Long,

    val createdAt: LocalDateTime = LocalDateTime.now()
)
```

### Comment实体
```kotlin
@Entity
@Table(name = "comments")
data class Comment(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false)
    val videoId: Long,

    @Column(nullable = false)
    val userId: Long,

    @Column(nullable = false, columnDefinition = "TEXT")
    val content: String,

    val parentId: Long? = null,
    val replyToUserId: Long? = null,

    val likeCount: Long = 0,
    val replyCount: Long = 0,

    val status: Int = 1, // 0-删除, 1-正常, 2-隐藏

    val createdAt: LocalDateTime = LocalDateTime.now(),
    val updatedAt: LocalDateTime = LocalDateTime.now()
)
```

### Follow实体
```kotlin
@Entity
@Table(name = "follows")
data class Follow(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false)
    val userId: Long,        // 关注者ID

    @Column(nullable = false)
    val followUserId: Long,  // 被关注者ID

    val createdAt: LocalDateTime = LocalDateTime.now()
)
```

## ⚡ 性能优化

### 缓存策略
- **点赞状态缓存**: `like:user:{userId}:video:{videoId}` (TTL: 1天)
- **视频点赞数缓存**: `video:like_count:{videoId}` (TTL: 10分钟)
- **用户关注数缓存**: `user:follow_count:{userId}` (TTL: 30分钟)

### 数据库优化
- **联合索引**: `(user_id, video_id)`, `(video_id, created_at)`
- **读写分离**: 读请求使用从库，写请求使用主库
- **分表策略**: 按时间分表，超大数据表拆分

### 并发控制
```kotlin
@Service
class LikeService {
    @Transactional
    fun likeVideo(userId: Long, videoId: Long): LikeResult {
        // 使用分布式锁防止重复点赞
        val lockKey = "like:lock:$userId:$videoId"
        val lock = redisLock.tryLock(lockKey, 10, TimeUnit.SECONDS)

        if (!lock) {
            throw BusinessException("操作过于频繁，请稍后再试")
        }

        try {
            // 点赞逻辑
            return performLikeOperation(userId, videoId)
        } finally {
            redisLock.unlock(lockKey)
        }
    }
}
```

## 🚀 部署运行

### 环境要求
```yaml
# application.yml
spring:
  datasource:
    url: jdbc:mysql://mysql:3306/tiktok_db
    username: root
    password: Lgy123456

  redis:
    host: redis
    port: 6379

server:
  port: 8082
```

### Docker部署
```dockerfile
FROM openjdk:11-jre-slim
COPY target/interact-service-1.0.0-SNAPSHOT.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app.jar"]
```

## 📊 监控指标

### 业务指标
- **点赞QPS**: 点赞操作频率
- **评论发布数**: 每日评论数量
- **关注增长**: 每日新增关注数

### 性能指标
- **响应时间**: 各接口平均响应时间
- **缓存命中率**: Redis缓存命中率
- **数据库连接池**: 连接池使用情况
