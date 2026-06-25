package com.tiktok.user.service

import co.elastic.clients.elasticsearch.ElasticsearchClient
import co.elastic.clients.elasticsearch._types.FieldValue
import co.elastic.clients.elasticsearch._types.SortOrder
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery
import co.elastic.clients.elasticsearch._types.query_dsl.MultiMatchQuery
import co.elastic.clients.elasticsearch._types.query_dsl.Query
import co.elastic.clients.elasticsearch._types.query_dsl.TermQuery
import co.elastic.clients.elasticsearch.core.BulkRequest
import co.elastic.clients.elasticsearch.core.BulkResponse
import co.elastic.clients.elasticsearch.core.DeleteRequest
import co.elastic.clients.elasticsearch.core.IndexRequest
import co.elastic.clients.elasticsearch.core.SearchRequest
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem
import co.elastic.clients.elasticsearch.core.search.Hit
import co.elastic.clients.elasticsearch.indices.CreateIndexRequest
import co.elastic.clients.elasticsearch.indices.ExistsRequest
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import com.tiktok.user.document.VideoDocument
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import javax.annotation.PostConstruct
import javax.annotation.PreDestroy

/**
 * Elasticsearch 服务类
 * 负责视频索引的创建、写入、删除和搜索
 */
@Service
open class ElasticsearchService {

    private val logger = LoggerFactory.getLogger(ElasticsearchService::class.java)

    @Autowired
    private lateinit var elasticsearchClient: ElasticsearchClient

    @Value("\${elasticsearch.index.videos:tiktok_videos}")
    private lateinit var videoIndexName: String

    private val objectMapper = ObjectMapper().registerKotlinModule()

    companion object {
        const val IK_ANALYZER = "ik_max_word"
        const val IK_SEARCH_ANALYZER = "ik_smart"
    }

    @PostConstruct
    fun init() {
        try {
            createIndexIfNotExists()
            logger.info("Elasticsearch service initialized, index: $videoIndexName")
        } catch (e: Exception) {
            logger.warn("Failed to initialize Elasticsearch index, will retry later: ${e.message}")
        }
    }

    @PreDestroy
    fun destroy() {
        logger.info("Elasticsearch service destroyed")
    }

    fun createIndexIfNotExists() {
        try {
            val existsResponse = elasticsearchClient.indices().exists(
                ExistsRequest.Builder().index(videoIndexName).build()
            )

            if (!existsResponse.value()) {
                createIndex()
                logger.info("Created Elasticsearch index: $videoIndexName")
            } else {
                logger.info("Elasticsearch index already exists: $videoIndexName")
            }
        } catch (e: Exception) {
            logger.error("Failed to check/create index: ${e.message}", e)
            throw e
        }
    }

    fun createIndex() {
        val jsonMap = mapOf(
            "settings" to mapOf(
                "number_of_shards" to 1,
                "number_of_replicas" to 0,
                "analysis" to mapOf(
                    "analyzer" to mapOf(
                        "ik_analyzer" to mapOf(
                            "type" to "custom",
                            "tokenizer" to "ik_max_word",
                            "filter" to listOf("lowercase")
                        ),
                        "ik_search_analyzer" to mapOf(
                            "type" to "custom",
                            "tokenizer" to "ik_smart",
                            "filter" to listOf("lowercase")
                        )
                    )
                )
            ),
            "mappings" to mapOf(
                "properties" to mapOf(
                    "id" to mapOf("type" to "long"),
                    "userId" to mapOf("type" to "long"),
                    "nickname" to mapOf(
                        "type" to "text",
                        "analyzer" to IK_ANALYZER,
                        "search_analyzer" to IK_SEARCH_ANALYZER,
                        "fields" to mapOf("keyword" to mapOf("type" to "keyword"))
                    ),
                    "title" to mapOf(
                        "type" to "text",
                        "analyzer" to IK_ANALYZER,
                        "search_analyzer" to IK_SEARCH_ANALYZER
                    ),
                    "description" to mapOf(
                        "type" to "text",
                        "analyzer" to IK_ANALYZER,
                        "search_analyzer" to IK_SEARCH_ANALYZER
                    ),
                    "tags" to mapOf(
                        "type" to "text",
                        "analyzer" to IK_ANALYZER,
                        "search_analyzer" to IK_SEARCH_ANALYZER
                    ),
                    "cover" to mapOf("type" to "keyword"),
                    "videoUrl" to mapOf("type" to "keyword"),
                    "duration" to mapOf("type" to "long"),
                    "viewCount" to mapOf("type" to "long"),
                    "likeCount" to mapOf("type" to "long"),
                    "commentCount" to mapOf("type" to "long"),
                    "shareCount" to mapOf("type" to "long"),
                    "favoriteCount" to mapOf("type" to "long"),
                    "hotScore" to mapOf("type" to "double"),
                    "privacy" to mapOf("type" to "integer"),
                    "status" to mapOf("type" to "integer"),
                    "auditStatus" to mapOf("type" to "integer"),
                    "createdAt" to mapOf("type" to "date", "format" to "yyyy-MM-dd'T'HH:mm:ss||epoch_millis"),
                    "updatedAt" to mapOf("type" to "date", "format" to "yyyy-MM-dd'T'HH:mm:ss||epoch_millis")
                )
            )
        )

        val request = co.elastic.clients.elasticsearch.indices.CreateIndexRequest.of { builder ->
            builder.index(videoIndexName)
            builder.withJson(java.io.StringReader(objectMapper.writeValueAsString(jsonMap)))
        }

        elasticsearchClient.indices().create(request)
        logger.info("Successfully created index with IK analyzer: $videoIndexName")
    }

    fun indexVideo(video: VideoDocument): Boolean {
        return try {
            val request = IndexRequest.of<VideoDocument> { builder ->
                builder.index(videoIndexName)
                builder.id(video.id.toString())
                builder.document(video)
            }

            val response = elasticsearchClient.index(request)
            logger.debug("Indexed video: id=${video.id}, result=${response.result()}")
            true
        } catch (e: Exception) {
            logger.error("Failed to index video: id=${video.id}", e)
            false
        }
    }

    fun bulkIndexVideos(videos: List<VideoDocument>): Int {
        if (videos.isEmpty()) {
            return 0
        }

        return try {
            val request = BulkRequest.of { builder ->
                videos.forEach { video ->
                    builder.operations { op ->
                        op.index<VideoDocument> { idx ->
                            idx.index(videoIndexName)
                            idx.id(video.id.toString())
                            idx.document(video)
                        }
                    }
                }
                builder.refresh(co.elastic.clients.elasticsearch._types.Refresh.WaitFor)
            }

            val response: BulkResponse = elasticsearchClient.bulk(request)

            if (response.errors()) {
                var errorCount = 0
                response.items().forEach { item: BulkResponseItem ->
                    if (item.error() != null) {
                        errorCount++
                        logger.error("Bulk index error for doc ${item.id()}: ${item.error()?.reason()}")
                    }
                }
                logger.warn("Bulk index completed with $errorCount errors, ${videos.size - errorCount} successful")
            } else {
                logger.info("Bulk indexed ${videos.size} videos successfully")
            }

            videos.size - response.items().count { it.error() != null }
        } catch (e: Exception) {
            logger.error("Failed to bulk index videos", e)
            0
        }
    }

    fun deleteVideo(videoId: Long): Boolean {
        return try {
            val request = DeleteRequest.of { builder ->
                builder.index(videoIndexName)
                builder.id(videoId.toString())
            }

            val response = elasticsearchClient.delete(request)
            logger.debug("Deleted video: id=$videoId, result=${response.result()}")
            true
        } catch (e: Exception) {
            logger.error("Failed to delete video: id=$videoId", e)
            false
        }
    }

    fun searchVideos(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 20
    ): Pair<List<VideoDocument>, Long> {
        if (keyword.isBlank()) {
            return Pair(emptyList(), 0L)
        }

        return try {
            val multiMatchQuery = MultiMatchQuery.of { mm ->
                mm.query(keyword)
                mm.fields("title^3", "tags^2", "description", "nickname")
                mm.type(co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType.BestFields)
                mm.fuzziness("AUTO")
            }

            val statusFilter = TermQuery.of { t ->
                t.field("status")
                t.value(FieldValue.of(2))
            }

            val auditStatusFilter = TermQuery.of { t ->
                t.field("auditStatus")
                t.value(FieldValue.of(2))
            }

            val privacyFilter = TermQuery.of { t ->
                t.field("privacy")
                t.value(FieldValue.of(0))
            }

            val boolQuery = BoolQuery.of { b ->
                b.must(Query.of { it.multiMatch(multiMatchQuery) })
                b.filter(
                    Query.of { it.term(statusFilter) },
                    Query.of { it.term(auditStatusFilter) },
                    Query.of { it.term(privacyFilter) }
                )
            }

            val searchRequest = SearchRequest.of { s ->
                s.index(videoIndexName)
                s.query(Query.of { it.bool(boolQuery) })
                s.from((page - 1) * pageSize)
                s.size(pageSize)
                s.sort { so -> so.score { sc -> sc.order(SortOrder.Desc) } }
                s.sort { so -> so.field { f -> f.field("hotScore").order(SortOrder.Desc) } }
                s.sort { so -> so.field { f -> f.field("viewCount").order(SortOrder.Desc) } }
            }

            val response = elasticsearchClient.search(searchRequest, VideoDocument::class.java)

            val videos = response.hits().hits().mapNotNull { hit: Hit<VideoDocument> -> hit.source() }
            val total = response.hits().total()?.value() ?: 0L

            logger.debug("Search completed: keyword=$keyword, total=$total, returned=${videos.size}")
            Pair(videos, total)
        } catch (e: Exception) {
            logger.error("Failed to search videos: keyword=$keyword", e)
            Pair(emptyList(), 0L)
        }
    }

    fun getDocumentCount(): Long {
        return try {
            val countResponse = elasticsearchClient.count { it.index(videoIndexName) }
            countResponse.count()
        } catch (e: Exception) {
            logger.error("Failed to get document count", e)
            0L
        }
    }
}
