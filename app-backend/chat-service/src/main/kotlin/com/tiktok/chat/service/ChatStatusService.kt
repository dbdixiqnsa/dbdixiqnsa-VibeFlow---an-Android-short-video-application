package com.tiktok.chat.service

import com.tiktok.chat.entity.ChatStatus
import com.tiktok.chat.entity.ChatStatusType
import com.tiktok.chat.repository.ChatStatusRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import javax.annotation.PostConstruct
import java.time.LocalDateTime

/**
 * 聊天状态服务
 */
@Service
open class ChatStatusService(
    private val chatStatusRepository: ChatStatusRepository
) {

    private val logger = LoggerFactory.getLogger(ChatStatusService::class.java)

    init {
        logger.info("ChatStatusService constructor called with chatStatusRepository: $chatStatusRepository")
    }

    @PostConstruct
    fun init() {
        logger.info("ChatStatusService @PostConstruct called with chatStatusRepository: $chatStatusRepository")
    }

    /**
     * 获取聊天状态 - 查找两个方向的记录
     */
    fun getChatStatus(userId: Long, otherUserId: Long): ChatStatus? {
        // 首先查找当前用户作为发起者的记录
        var status = chatStatusRepository.findByUserIdAndOtherUserId(userId, otherUserId)
        if (status != null) {
            return status
        }

        // 如果没找到，查找对方作为发起者的记录
        status = chatStatusRepository.findByUserIdAndOtherUserId(otherUserId, userId)
        if (status != null) {
            // 如果找到的是对方发起的记录，需要根据当前用户的角色调整状态含义
            // 如果当前用户是接收者（otherUserId是发起者），返回PENDING表示待确认
            // 如果当前用户是发起者，返回CONFIRMED（因为已经发送了消息）
            return when (status.status) {
                ChatStatusType.PENDING -> {
                    // 对方发起的PENDING状态，对当前用户来说是待确认
                    status
                }
                ChatStatusType.CONFIRMED -> status
                ChatStatusType.REJECTED -> status
                ChatStatusType.BLOCKED -> status
                ChatStatusType.MUTUAL -> status
            }
        }

        return null
    }

    /**
     * 检查聊天是否已确认
     */
    fun isChatConfirmed(userId: Long, otherUserId: Long): Boolean {
        val status = getChatStatus(userId, otherUserId)
        return status?.status == ChatStatusType.CONFIRMED
    }

    /**
     * 确认聊天
     */
    @Transactional
    fun confirmChat(userId: Long, otherUserId: Long): ChatStatus {
        var status = getChatStatus(userId, otherUserId)

        if (status == null) {
            status = ChatStatus(
                userId = userId,
                otherUserId = otherUserId,
                status = ChatStatusType.CONFIRMED,
                messageCount = 0
            )
        } else {
            status = status.copy(
                status = ChatStatusType.CONFIRMED,
                updatedAt = LocalDateTime.now()
            )
        }

        return chatStatusRepository.save(status)
    }

    /**
     * 拒绝聊天
     */
    @Transactional
    fun rejectChat(userId: Long, otherUserId: Long): ChatStatus {
        var status = getChatStatus(userId, otherUserId)

        if (status == null) {
            status = ChatStatus(
                userId = userId,
                otherUserId = otherUserId,
                status = ChatStatusType.REJECTED,
                messageCount = 0
            )
        } else {
            status = status.copy(
                status = ChatStatusType.REJECTED,
                updatedAt = LocalDateTime.now()
            )
        }

        return chatStatusRepository.save(status)
    }

    /**
     * 更新消息计数
     */
    @Transactional
    fun updateMessageCount(userId: Long, otherUserId: Long, newMessageCount: Int): ChatStatus {
        var status = getChatStatus(userId, otherUserId)

        if (status == null) {
            status = ChatStatus(
                userId = userId,
                otherUserId = otherUserId,
                status = ChatStatusType.PENDING,
                messageCount = newMessageCount
            )
        } else {
            status = status.copy(
                messageCount = newMessageCount,
                lastMessageTime = LocalDateTime.now(),
                updatedAt = LocalDateTime.now()
            )
        }

        return chatStatusRepository.save(status)
    }

    /**
     * 增加消息计数
     */
    @Transactional
    fun incrementMessageCount(userId: Long, otherUserId: Long): ChatStatus {
        val status = getChatStatus(userId, otherUserId)
        val newCount = (status?.messageCount ?: 0) + 1
        return updateMessageCount(userId, otherUserId, newCount)
    }
}