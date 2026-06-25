package com.tiktok.interact.service

import com.tiktok.interact.feign.UserFeignClient
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service
import org.springframework.kafka.core.KafkaTemplate
import com.fasterxml.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * 异步更新 user-service 侧的计数，避免在主事务路径中同步等待远端响应。
 */
@Service
open class AsyncUserCountUpdater(
    private val userFeignClient: UserFeignClient
    , private val kafkaTemplate: KafkaTemplate<String, String>
    , private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(AsyncUserCountUpdater::class.java)

    @Async
    open fun incrementCounts(followerId: Long, followingId: Long) {
        val eventId = UUID.randomUUID().toString()
        try {
            userFeignClient.incrementFollowCount(followerId, eventId)
            userFeignClient.incrementFollowerCount(followingId, eventId)
        } catch (e: Exception) {
            logger.error("async incrementCounts failed for $followerId -> $followingId, publishing to kafka", e)
            // 持久化到 Kafka 失败队列，供定期补偿重试
            try {
                val payload = mapOf(
                    "eventId" to eventId,
                    "action" to "increment",
                    "followerId" to followerId,
                    "followingId" to followingId
                )
                val json = objectMapper.writeValueAsString(payload)
                kafkaTemplate.send("user-count-failures", eventId, json)
            } catch (ke: Exception) {
                logger.error("failed to publish failed incrementCounts to kafka", ke)
            }
        }
    }

    @Async
    open fun decrementCounts(followerId: Long, followingId: Long) {
        val eventId = UUID.randomUUID().toString()
        try {
            userFeignClient.decrementFollowCount(followerId, eventId)
            userFeignClient.decrementFollowerCount(followingId, eventId)
        } catch (e: Exception) {
            logger.error("async decrementCounts failed for $followerId -> $followingId, publishing to kafka", e)
            try {
                val payload = mapOf(
                    "eventId" to eventId,
                    "action" to "decrement",
                    "followerId" to followerId,
                    "followingId" to followingId
                )
                val json = objectMapper.writeValueAsString(payload)
                kafkaTemplate.send("user-count-failures", eventId, json)
            } catch (ke: Exception) {
                logger.error("failed to publish failed decrementCounts to kafka", ke)
            }
        }
    }
}

