package com.tiktok.ai.config

import co.elastic.clients.elasticsearch.ElasticsearchClient
import co.elastic.clients.json.jackson.JacksonJsonpMapper
import co.elastic.clients.transport.ElasticsearchTransport
import co.elastic.clients.transport.rest_client.RestClientTransport
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.apache.http.HttpHost
import org.elasticsearch.client.RestClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ElasticsearchConfig {

    private val logger = LoggerFactory.getLogger(ElasticsearchConfig::class.java)

    @Value("\${elasticsearch.host:localhost}")
    private lateinit var host: String

    @Value("\${elasticsearch.port:9200}")
    private var port: Int = 9200

    @Value("\${elasticsearch.index:tiktok_products}")
    private lateinit var indexName: String

    @Bean
    fun elasticsearchClient(): ElasticsearchClient {
        val builder = RestClient.builder(HttpHost(host, port, "http"))

        val restClient = builder.build()

        val objectMapper = jacksonObjectMapper().apply {
            registerModule(JavaTimeModule())
            disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        }

        val transport: ElasticsearchTransport = RestClientTransport(
            restClient,
            JacksonJsonpMapper(objectMapper)
        )

        logger.info("Elasticsearch configured: $host:$port, index: $indexName")
        return ElasticsearchClient(transport)
    }

    @Bean
    fun elasticsearchIndexName(): String = indexName
}
