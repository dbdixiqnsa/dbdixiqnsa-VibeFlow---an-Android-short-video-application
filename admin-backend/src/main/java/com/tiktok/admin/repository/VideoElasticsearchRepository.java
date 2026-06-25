package com.tiktok.admin.repository;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.DeleteRequest;
import co.elastic.clients.elasticsearch.core.DeleteResponse;
import co.elastic.clients.elasticsearch.core.GetRequest;
import co.elastic.clients.elasticsearch.core.GetResponse;
import com.tiktok.admin.config.ElasticsearchConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.io.IOException;

/**
 * Elasticsearch 视频索引仓库
 * 用于管理员操作同步 ES 索引
 */
@Repository
public class VideoElasticsearchRepository {

    private static final Logger logger = LoggerFactory.getLogger(VideoElasticsearchRepository.class);

    private final ElasticsearchClient esClient;

    @Autowired
    public VideoElasticsearchRepository(ElasticsearchConfig esConfig) {
        this.esClient = esConfig.getClient();
    }

    /**
     * 根据视频ID删除 ES 索引中的文档
     *
     * @param videoId 视频ID
     * @return 是否删除成功
     */
    public boolean deleteVideo(Long videoId) {
        try {
            String indexName = "tiktok_videos";
            logger.info("从ES删除视频索引, videoId={}, index={}", videoId, indexName);

            // 先检查文档是否存在
            GetRequest getRequest = GetRequest.of(g -> g
                .index(indexName)
                .id(String.valueOf(videoId))
            );

            GetResponse<?> getResponse = esClient.get(getRequest, Object.class);

            if (!getResponse.found()) {
                logger.info("ES中未找到视频文档, videoId={}", videoId);
                return true; // 文档不存在视为删除成功
            }

            // 删除文档，使用 refresh=true 使删除立即生效
            DeleteRequest deleteRequest = DeleteRequest.of(d -> d
                .index(indexName)
                .id(String.valueOf(videoId))
                .refresh(co.elastic.clients.elasticsearch._types.Refresh.True)
            );

            DeleteResponse response = esClient.delete(deleteRequest);

            logger.info("ES删除视频索引成功, videoId={}, result={}", videoId, response.result());
            return true;
        } catch (IOException e) {
            logger.error("ES删除视频索引失败, videoId={}, error={}", videoId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * 检查视频是否存在于ES中
     *
     * @param videoId 视频ID
     * @return 是否存在
     */
    public boolean existsVideo(Long videoId) {
        try {
            String indexName = "tiktok_videos";
            GetRequest getRequest = GetRequest.of(g -> g
                .index(indexName)
                .id(String.valueOf(videoId))
            );

            GetResponse<?> response = esClient.get(getRequest, Object.class);
            return response.found();
        } catch (IOException e) {
            logger.error("检查ES视频存在性失败, videoId={}, error={}", videoId, e.getMessage(), e);
            return false;
        }
    }
}
