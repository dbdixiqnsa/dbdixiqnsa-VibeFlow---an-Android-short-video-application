# Elasticsearch 搜索集成实施指南

## 概述

本项目将视频搜索从 MySQL LIKE 模糊匹配改造为 Elasticsearch 全文搜索，支持中文分词和相关度排序。

## 已完成的修改

### 1. user-service (Kotlin/Spring Boot)

**新增文件:**
- `document/VideoDocument.kt` - ES 视频文档模型
- `service/ElasticsearchService.kt` - ES 服务类（索引管理、数据同步、搜索）
- `config/ElasticsearchConfig.kt` - ES 客户端配置
- `scheduler/ElasticsearchSyncScheduler.kt` - 定时同步调度器

**修改文件:**
- `pom.xml` - 添加 ES 客户端依赖
- `application.yml` - 添加 ES 配置
- `UserServiceApplication.kt` - 启用 @EnableScheduling
- `VideoRepository.kt` - 添加同步查询方法
- `VideoServiceImpl.kt` - 添加 ES 同步触发逻辑
- `UserRepository.kt` - 添加对 UserRepository 的引用

### 2. recommend-service (Go)

**新增文件:**
- `repository/elasticsearch.go` - ES 客户端和仓库

**修改文件:**
- `go.mod` - 添加 ES 客户端依赖
- `service/recommend.go` - 修改 SearchVideos 使用 ES
- `main.go` - 初始化 ES 仓库

### 3. Docker 配置

**修改文件:**
- `docker-compose.yml` - 添加 ELASTICSEARCH_HOST 环境变量

---

## 部署步骤

### 1. 安装 IK 中文分词器

IK 分词器是中文搜索的关键组件。有两种安装方式：

**方式一：通过 Docker exec 安装（推荐）**

```bash
# 进入容器安装插件
docker exec tiktok-elasticsearch bin/elasticsearch-plugin install \
  https://get.infini.cloud/elasticsearch/analysis-ik/8.11.1 --batch

# 重启容器使插件生效
docker-compose restart elasticsearch

# 验证安装
docker exec tiktok-elasticsearch bin/elasticsearch-plugin list
```

> 注意：IK 分词器已迁移到新的仓库，正确的安装地址是 `https://get.infini.cloud/elasticsearch/analysis-ik/{版本号}`

**方式二：手动下载挂载**

```bash
# 下载 IK 分词器
cd app-backend/elasticsearch/ik-plugins
wget https://github.com/medcl/elasticsearch-analysis-ik/releases/download/v8.11.1/elasticsearch-analysis-ik-8.11.1.zip

# 修改 docker-compose.yml 中的 volumes 配置
# - ./elasticsearch/ik-plugins:/usr/share/elasticsearch/plugins/ik

# 重启容器
docker-compose up -d elasticsearch
```

### 2. 重新构建并启动服务

```bash
# 重新构建 user-service
cd app-backend
docker-compose build user-service

# 重新构建 recommend-service
docker-compose build recommend-service

# 启动服务
docker-compose up -d user-service recommend-service

# 查看日志
docker-compose logs -f user-service
```

### 3. 验证部署

```bash
# 检查 user-service 日志
docker-compose logs -f user-service | grep -i elasticsearch

# 检查 recommend-service 日志
docker-compose logs -f recommend-service | grep -i elasticsearch

# 测试 ES 连接
curl http://localhost:9200

# 查看索引
curl http://localhost:9200/_cat/indices

# 检查分词器
curl http://localhost:9200/_nodes/plugins
```

### 4. 手动触发全量同步

```bash
# 查看 user-service 是否启动成功
docker-compose ps

# 进入容器执行同步
docker exec -it tiktok-user-service sh

# 在容器内可以通过日志观察同步情况
# 或者添加一个管理接口来手动触发同步
```

---

## 配置说明

### user-service 配置 (application.yml)

```yaml
elasticsearch:
  host: ${ELASTICSEARCH_HOST:localhost}
  port: ${ELASTICSEARCH_PORT:9200}
  index:
    videos: tiktok_videos
  sync:
    batch-size: 500
    full-sync-cron: "0 0 2 * * ?"  # 每天凌晨2点
    incremental-interval: 600000  # 每10分钟
```

### Docker 环境变量

| 变量名 | 说明 | 默认值 |
|--------|------|--------|
| ELASTICSEARCH_HOST | ES 主机地址 | localhost |
| ELASTICSEARCH_PORT | ES 端口 | 9200 |

---

## 搜索功能说明

### 搜索字段权重

| 字段 | 权重 | 说明 |
|------|------|------|
| title | 3x | 标题匹配权重最高 |
| tags | 2x | 标签次之 |
| description | 1x | 描述 |
| nickname | 1x | 发布者昵称 |

### 搜索排序规则

1. **相关度分数** - ES 计算的匹配相关度
2. **热度分 (hotScore)** - 视频热度
3. **播放量 (viewCount)** - 观看次数

### 过滤条件

搜索结果只返回同时满足以下条件的视频：
- `status = 2` (已完成)
- `auditStatus = 2` (审核通过)
- `privacy = 0` (公开)

---

## 定时同步策略

### 全量同步
- **频率**: 每天凌晨 2:00
- **范围**: 所有已审核通过的视频
- **用途**: 确保数据一致性

### 增量同步
- **频率**: 每 10 分钟
- **范围**: 最近 10 分钟内有更新的视频
- **用途**: 快速同步新发布/更新的视频

### 启动时同步
- **触发**: 应用启动时
- **范围**: 所有已审核通过的视频
- **用途**: 确保索引初始化

---

## 故障排查

### ES 连接失败

```bash
# 检查 ES 容器是否运行
docker-compose ps elasticsearch

# 检查 ES 容器日志
docker-compose logs elasticsearch

# 检查网络连接
docker exec tiktok-user-service ping elasticsearch
```

### 同步失败

```bash
# 查看 user-service 日志
docker-compose logs user-service | grep -i elasticsearch

# 检查 ES 索引状态
curl http://localhost:9200/tiktok_videos/_stats
```

### 搜索结果不正确

```bash
# 检查索引内容
curl http://localhost:9200/tiktok_videos/_search?pretty

# 测试分词效果
curl -X POST http://localhost:9200/tiktok_videos/_analyze -H 'Content-Type: application/json' -d '
{
  "analyzer": "ik_max_word",
  "text": "这是一段测试文字"
}
'
```

---

## 性能优化建议

1. **索引优化**
   - 根据数据量调整 `number_of_shards` 和 `number_of_replicas`
   - 考虑按时间创建索引别名，实现滚动删除旧数据

2. **批量同步优化**
   - 调整 `batch-size` 参数
   - 考虑使用 Kafka 异步处理同步

3. **搜索优化**
   - 使用 `filter` 而非 `query` 处理精确匹配字段
   - 开启查询缓存
   - 使用 `bool` 查询的 `should` 替代 `multi_match` 提高灵活性

---

## 相关文件路径

```
app-backend/
├── docker-compose.yml
├── user-service/
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/
│       ├── kotlin/com/tiktok/user/
│       │   ├── UserServiceApplication.kt
│       │   ├── config/
│       │   │   └── ElasticsearchConfig.kt
│       │   ├── document/
│       │   │   └── VideoDocument.kt
│       │   ├── scheduler/
│       │   │   └── ElasticsearchSyncScheduler.kt
│       │   ├── service/
│       │   │   ├── ElasticsearchService.kt
│       │   │   └── VideoServiceImpl.kt
│       │   └── repository/
│       │       └── VideoRepository.kt
│       └── resources/
│           └── application.yml
├── recommend-service/
│   ├── go.mod
│   ├── main.go
│   └── internal/
│       ├── repository/
│       │   └── elasticsearch.go
│       └── service/
│           └── recommend.go
└── elasticsearch/
    └── ik-plugins/
        └── (IK分词器插件)
```
