# IK Analyzer 分词器插件目录

## 说明

此目录用于存放 Elasticsearch IK 分词器插件。

## 安装步骤

1. 下载 IK 分词器插件 (版本需匹配 Elasticsearch 8.11.1):

```bash
# 在宿主机执行
cd app-backend/elasticsearch/ik-plugins

# 下载 IK 分词器 (for ES 8.11.x)
wget https://github.com/medcl/elasticsearch-analysis-ik/releases/download/v8.11.1/elasticsearch-analysis-ik-8.11.1.zip
```

2. 或者使用 Docker 命令安装:

```bash
docker exec tiktok-elasticsearch bin/elasticsearch-plugin install https://github.com/medcl/elasticsearch-analysis-ik/releases/download/v8.11.1/elasticsearch-analysis-ik-8.11.1.zip --batch
```

3. 重启 Elasticsearch 容器:

```bash
docker-compose restart elasticsearch
```

4. 验证安装:

```bash
curl http://localhost:9200/_cat/plugins
```

应该能看到 `analysis-ik` 插件。

## 手动挂载方式 (备选)

如果上面的方法不行，可以使用 volume 挂载方式:

1. 下载 zip 文件到此目录
2. 修改 docker-compose.yml 中 elasticsearch 的 volumes 配置
3. 重启容器

## 参考链接

- IK 分词器 GitHub: https://github.com/medcl/elasticsearch-analysis-ik
- ES 8.11.1 对应 IK 版本: v8.11.1
