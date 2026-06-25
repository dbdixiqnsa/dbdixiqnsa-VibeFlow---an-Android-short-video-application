package com.tiktok.interact.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.tiktok.interact.feign.UserFeignClient
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Service

/**
 * 监听失败队列并进行定期补偿重试
 */
@Service
open class FailedCountRetryConsumer(
    private val objectMapper: ObjectMapper,
    private val userFeignClient: UserFeignClient
) {
    private val logger = LoggerFactory.getLogger(FailedCountRetryConsumer::class.java)

    @KafkaListener(topics = ["user-count-failures"], groupId = "interact-service-retry")
    fun listen(message: String) {
        try {
            val node = objectMapper.readTree(message)
            val eventId = node.get("eventId").asText()
            val action = node.get("action").asText()
            val followerId = node.get("followerId").asLong()
            val followingId = node.get("followingId").asLong()

            logger.info("Retrying failed count update: eventId=$eventId action=$action $followerId->$followingId")
            when (action) {
                "increment" -> {
                    userFeignClient.incrementFollowCount(followerId, eventId)
                    userFeignClient.incrementFollowerCount(followingId, eventId)
                }
                "decrement" -> {
                    userFeignClient.decrementFollowCount(followerId, eventId)
                    userFeignClient.decrementFollowerCount(followingId, eventId)
                }
                else -> logger.warn("Unknown action in failed message: $action")
            }
        } catch (e: Exception) {
            logger.error("Failed to process retry message, will remain in topic for later retry", e)
            // Kafka 自动重试或 DLQ 可由 Kafka 配置管理；这里简单记录错误，以便人工介入
        }
    }
}

