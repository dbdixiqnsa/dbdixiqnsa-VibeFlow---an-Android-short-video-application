package com.tiktok.chat.service

import com.tiktok.chat.entity.OnlineStatus
import com.tiktok.chat.entity.OnlineStatusType
import com.tiktok.chat.repository.OnlineStatusRepository
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

/**
 * 在线状态服务
 */
@Service
open class OnlineStatusService(
    private val onlineStatusRepository: OnlineStatusRepository,
    private val eventPublisher: ApplicationEventPublisher
) {

    private val logger = LoggerFactory.getLogger(OnlineStatusService::class.java)

    /**
     * 更新用户在线状态
     */
    @Transactional
    fun updateUserStatus(userId: Long, status: OnlineStatusType, deviceInfo: String? = null) {
        val existingStatus = onlineStatusRepository.findByUserId(userId)

        if (existingStatus != null) {
            // 更新现有状态
            val updatedStatus = existingStatus.updateStatus(status, deviceInfo)
            onlineStatusRepository.save(updatedStatus)
        } else {
            // 创建新状态记录
            val newStatus = OnlineStatus(
                userId = userId,
                status = status,
                deviceInfo = deviceInfo
            )
            onlineStatusRepository.save(newStatus)
        }

        // 发布状态变更事件
        eventPublisher.publishEvent(OnlineStatusChangeEvent(userId, status, existingStatus?.lastSeen))

        logger.debug("Updated status for user $userId to $status")
    }

    /**
     * 获取用户在线状态
     */
    fun getUserStatus(userId: Long): OnlineStatus? {
        return onlineStatusRepository.findByUserId(userId)
    }

    /**
     * 获取所有在线用户
     */
    fun getOnlineUsers(): List<OnlineStatus> {
        return onlineStatusRepository.findByStatus(OnlineStatusType.ONLINE)
    }

    /**
     * 检查用户是否在线
     */
    fun isUserOnline(userId: Long): Boolean {
        val status = onlineStatusRepository.findByUserId(userId)
        return status?.status == OnlineStatusType.ONLINE
    }

    /**
     * 获取最近活跃的用户
     */
    fun getRecentlyActiveUsers(since: LocalDateTime): List<OnlineStatus> {
        return onlineStatusRepository.findAll().filter { it.lastSeen.isAfter(since) }
    }

    /**
     * 获取在线好友列表
     */
    fun getOnlineFriends(userId: Long, friendIds: List<Long>): List<OnlineStatus> {
        if (friendIds.isEmpty()) {
            return emptyList()
        }
        return onlineStatusRepository.findByUserIdInAndStatus(friendIds, OnlineStatusType.ONLINE)
    }

    /**
     * 清理超时的在线状态（定时任务）
     */
    @Scheduled(fixedRate = 300000) // 每5分钟执行一次
    @Transactional
    fun cleanupTimeoutUsers() {
        val timeoutThreshold = LocalDateTime.now().minusMinutes(10) // 10分钟超时
        val now = LocalDateTime.now()

        // 查找所有超时的在线用户并标记为离线
        val timeoutUsers = onlineStatusRepository.findByStatus(OnlineStatusType.ONLINE)
            .filter { it.lastSeen.isBefore(timeoutThreshold) }

        var updatedCount = 0
        timeoutUsers.forEach { userStatus ->
            val updatedStatus = userStatus.copy(
                status = OnlineStatusType.OFFLINE,
                updatedAt = now
            )
            onlineStatusRepository.save(updatedStatus)
            updatedCount++

            // 发布离线状态变更事件
            try {
                eventPublisher.publishEvent(OnlineStatusChangeEvent(userStatus.userId, OnlineStatusType.OFFLINE, now))
            } catch (e: Exception) {
                logger.warn("Failed to publish offline status event for user ${userStatus.userId}", e)
            }
        }

        if (updatedCount > 0) {
            logger.info("Marked $updatedCount users as offline due to timeout")
        }
    }

    /**
     * 获取在线用户统计
     */
    fun getOnlineStats(): Map<String, Any> {
        val onlineUsers = getOnlineUsers()
        val totalOnline = onlineUsers.size
        val recentlyActive = getRecentlyActiveUsers(LocalDateTime.now().minusHours(1)).size

        return mapOf(
            "totalOnline" to totalOnline,
            "recentlyActive" to recentlyActive,
            "onlineUsers" to onlineUsers.map { mapOf(
                "userId" to it.userId,
                "lastSeen" to it.lastSeen,
                "deviceInfo" to it.deviceInfo
            )}
        )
    }
}