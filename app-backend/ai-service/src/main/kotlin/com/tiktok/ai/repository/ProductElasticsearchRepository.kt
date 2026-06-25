package com.tiktok.ai.repository

import co.elastic.clients.elasticsearch.ElasticsearchClient
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery
import co.elastic.clients.elasticsearch._types.query_dsl.Query
import co.elastic.clients.elasticsearch.core.*
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation
import co.elastic.clients.elasticsearch.core.bulk.IndexOperation
import co.elastic.clients.elasticsearch.indices.CreateIndexRequest
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.tiktok.ai.entity.ProductDocument
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Repository

@Repository
class ProductElasticsearchRepository(
    private val esClient: ElasticsearchClient,
    @Qualifier("elasticsearchIndexName") private val indexName: String
) {
    private val logger = LoggerFactory.getLogger(ProductElasticsearchRepository::class.java)
    private val objectMapper: ObjectMapper = jacksonObjectMapper()

    @PostConstruct
    fun init() {
        try {
            createIndexIfNotExists()
        } catch (e: Exception) {
            logger.error("Failed to initialize ES index, will retry on first sync", e)
        }
    }

    /**
     * 创建索引（如果不存在），使用 IK 中文分词器
     */
    fun createIndexIfNotExists() {
        val exists = esClient.indices().exists { it.index(indexName) }
        if (exists.value()) {
            logger.info("ES index '$indexName' already exists")
            return
        }

        val mapping = """
            {
              "settings": {
                "number_of_shards": 1,
                "number_of_replicas": 0,
                "analysis": {
                  "analyzer": {
                    "ik_analyzer": {
                      "type": "custom",
                      "tokenizer": "ik_max_word",
                      "filter": ["lowercase"]
                    },
                    "ik_search_analyzer": {
                      "type": "custom",
                      "tokenizer": "ik_smart",
                      "filter": ["lowercase"]
                    }
                  }
                }
              },
              "mappings": {
                "properties": {
                  "id": {"type": "long"},
                  "title": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
                  "subtitle": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
                  "description": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
                  "brand": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
                  "categoryId": {"type": "long"},
                  "storeId": {"type": "long"},
                  "storeName": {"type": "text", "analyzer": "ik_analyzer", "search_analyzer": "ik_search_analyzer"},
                  "basePrice": {"type": "keyword"},
                  "sales": {"type": "long"},
                  "isActive": {"type": "boolean"},
                  "createdAt": {"type": "date", "format": "yyyy-MM-dd'T'HH:mm:ss||epoch_millis"},
                  "updatedAt": {"type": "date", "format": "yyyy-MM-dd'T'HH:mm:ss||epoch_millis"}
                }
              }
            }
        """.trimIndent()

        esClient.indices().create(
            CreateIndexRequest.of { it.index(indexName).withJson(mapping.byteInputStream()) }
        )
        logger.info("ES index '$indexName' created successfully with IK analyzer")
    }

    /**
     * 搜索商品 - 全文搜索
     */
    fun search(keyword: String, limit: Int = 10): List<ProductDocument> {
        val mustQueries = mutableListOf<Query>()

        // 多字段匹配：标题权重最高
        mustQueries.add(
            Query.of { q ->
                q.multiMatch { mm ->
                    mm.query(keyword)
                        .fields("title^3", "subtitle^2", "description", "brand", "storeName")
                        .type(co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType.BestFields)
                        .fuzziness("AUTO")
                }
            }
        )

        // 只搜索上架商品
        val boolQuery = BoolQuery.of { b ->
            b.must(mustQueries)
                .filter { f -> f.term { t -> t.field("isActive").value(true) } }
        }

        val response = esClient.search(
            SearchRequest.of { s ->
                s.index(indexName)
                    .query { q -> q.bool(boolQuery) }
                    .from(0)
                    .size(limit)
                    .sort { so -> so.score { sc -> sc.order(co.elastic.clients.elasticsearch._types.SortOrder.Desc) } }
            },
            ProductDocument::class.java
        )

        return response.hits().hits().mapNotNull { it.source() }
    }

    /**
     * 索引单个商品
     */
    fun indexProduct(doc: ProductDocument): Boolean {
        return try {
            val response = esClient.index(
                IndexRequest.of { i ->
                    i.index(indexName)
                        .id(doc.id.toString())
                        .document(doc)
                }
            )
            logger.debug("Indexed product ${doc.id}, result: ${response.result()}")
            true
        } catch (e: Exception) {
            logger.error("Failed to index product ${doc.id}", e)
            false
        }
    }

    /**
     * 批量索引商品
     */
    fun bulkIndex(products: List<ProductDocument>): Int {
        if (products.isEmpty()) return 0

        val operations = products.map { doc ->
            BulkOperation.of { op ->
                op.index(IndexOperation.of { i ->
                    i.index(indexName)
                        .id(doc.id.toString())
                        .document(doc)
                })
            }
        }

        val response = esClient.bulk { b -> b.operations(operations) }

        if (response.errors()) {
            response.items().filter { it.error() != null }.forEach { item ->
                logger.error("Bulk index error for id ${item.id()}: ${item.error()?.reason()}")
            }
        }

        val successCount = products.size - (response.items().count { it.error() != null })
        logger.info("Bulk indexed $successCount/${products.size} products to ES")
        return successCount
    }

    /**
     * 删除商品索引
     */
    fun deleteProduct(productId: Long): Boolean {
        return try {
            esClient.delete(
                DeleteRequest.of { d ->
                    d.index(indexName)
                        .id(productId.toString())
                }
            )
            logger.debug("Deleted product $productId from ES index")
            true
        } catch (e: Exception) {
            logger.error("Failed to delete product $productId from ES", e)
            false
        }
    }

    /**
     * 获取索引中的文档数量
     */
    fun getDocumentCount(): Long {
        return try {
            esClient.count { c -> c.index(indexName) }.count()
        } catch (e: Exception) {
            logger.error("Failed to get document count", e)
            0L
        }
    }
}
