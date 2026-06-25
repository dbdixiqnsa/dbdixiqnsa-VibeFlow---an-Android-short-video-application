package com.tiktok.user.config

import co.elastic.clients.elasticsearch.ElasticsearchClient
import co.elastic.clients.json.jackson.JacksonJsonpMapper
import co.elastic.clients.transport.ElasticsearchTransport
import co.elastic.clients.transport.rest_client.RestClientTransport
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import org.apache.http.HttpHost
import org.elasticsearch.client.RestClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Elasticsearch 客户端配置
 */
@Configuration
open class ElasticsearchConfig {

    private val logger = LoggerFactory.getLogger(ElasticsearchConfig::class.java)

    @Value("\${elasticsearch.host:localhost}")
    private lateinit var elasticsearchHost: String

    @Value("\${elasticsearch.port:9200}")
    private var elasticsearchPort: Int = 9200

    @Bean
    open fun elasticsearchClient(): ElasticsearchClient {
        logger.info("Creating Elasticsearch client: host=$elasticsearchHost, port=$elasticsearchPort")

        val restClient = RestClient.builder(
            HttpHost(elasticsearchHost, elasticsearchPort, "http")
        ).build()

        val objectMapper = ObjectMapper()
        objectMapper.registerModule(JavaTimeModule())
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)

        val transport: ElasticsearchTransport = RestClientTransport(
            restClient,
            JacksonJsonpMapper(objectMapper)
        )

        return ElasticsearchClient(transport)
    }
}
