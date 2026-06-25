package com.tiktok.chat.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.tiktok.chat.dto.*
import com.tiktok.chat.entity.Message
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import java.util.concurrent.ConcurrentHashMap

/**
 * WebSocket服务
 * 管理WebSocket连接和消息推送
 */
@Service
open class WebSocketService(
    private val objectMapper: ObjectMapper,
    private val onlineStatusService: OnlineStatusService
) {

    private val logger = LoggerFactory.getLogger(WebSocketService::class.java)

    // 存储用户ID到WebSocket会话的映射
    private val userSessions = ConcurrentHashMap<Long, MutableSet<WebSocketSession>>()

    // 存储会话ID到用户ID的映射（用于清理）
    private val sessionUserMap = ConcurrentHashMap<String, Long>()

    /**
     * 用户连接WebSocket（仅添加会话，不更新在线状态）
     */
    fun addUserSessionOnly(userId: Long, session: WebSocketSession) {
        userSessions.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }.add(session)
        sessionUserMap[session.id] = userId

        logger.info("User $userId connected via WebSocket session ${session.id} (status update skipped)")
    }

    /**
     * 用户连接WebSocket
     */
    fun addUserSession(userId: Long, session: WebSocketSession) {
        addUserSessionOnly(userId, session)

        // 在线状态更新现在通过事件异步处理
        logger.info("User $userId connected via WebSocket session ${session.id}")
    }

    /**
     * 用户断开WebSocket连接
     */
    fun removeUserSession(session: WebSocketSession) {
        val userId = sessionUserMap[session.id]
        if (userId != null) {
            userSessions[userId]?.remove(session)
            if (userSessions[userId]?.isEmpty() == true) {
                userSessions.remove(userId)
                // 更新用户离线状态
                onlineStatusService.updateUserStatus(userId, com.tiktok.chat.entity.OnlineStatusType.OFFLINE)
            }
            sessionUserMap.remove(session.id)
            logger.info("User $userId disconnected from WebSocket session ${session.id}")
        }
    }

    /**
     * 发送消息给指定用户
     */
    fun sendMessageToUser(userId: Long, message: Message) {
        val sessions = userSessions[userId]
        if (sessions.isNullOrEmpty()) {
            logger.debug("No active sessions found for user $userId")
            return
        }

        val payload = mapOf(
            "id" to message.id,
            "senderId" to message.senderId,
            "receiverId" to message.receiverId,
            "content" to message.content,
            "messageType" to message.messageType,
            "isRead" to message.isRead,
            "readAt" to message.readAt,
            "createdAt" to message.createdAt,
            "updatedAt" to message.updatedAt
        )
        val wrapper = mapOf("type" to "message", "payload" to payload, "data" to payload)
        val messageText = objectMapper.writeValueAsString(wrapper)

        sessions.forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(TextMessage(messageText))
                    logger.debug("Sent message ${message.id} to user $userId via session ${session.id}")
                }
            } catch (e: Exception) {
                logger.error("Failed to send message to session ${session.id}", e)
            }
        }
    }

    /**
     * 发送正在输入状态
     */
    fun sendTypingStatus(senderId: Long, receiverId: Long, isTyping: Boolean) {
        val sessions = userSessions[receiverId]
        if (sessions.isNullOrEmpty()) {
            return
        }

        val typingMessage = TypingMessage(
            senderId = senderId,
            receiverId = receiverId,
            isTyping = isTyping
        )

        val response = WebSocketResponse.message(typingMessage)
        val messageText = objectMapper.writeValueAsString(response)

        sessions.forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(TextMessage(messageText))
                }
            } catch (e: Exception) {
                logger.error("Failed to send typing status to session ${session.id}", e)
            }
        }
    }

    /**
     * 发送已读通知
     */
    fun sendReadNotification(readerId: Long, messageIds: List<Long>) {
        // 找到消息的发送者
        val senderId = findSenderIdFromMessageIds(messageIds)
        if (senderId == null || senderId == readerId) {
            return
        }

        val sessions = userSessions[senderId]
        if (sessions.isNullOrEmpty()) {
            return
        }

        val readMessage = ReadMessage(
            readerId = readerId,
            senderId = senderId,
            messageIds = messageIds
        )

        val response = WebSocketResponse.message(readMessage)
        val messageText = objectMapper.writeValueAsString(response)

        sessions.forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(TextMessage(messageText))
                }
            } catch (e: Exception) {
                logger.error("Failed to send read notification to session ${session.id}", e)
            }
        }
    }

    /**
     * 发送聊天状态更新通知
     */
    fun sendChatStatusUpdate(userId: Long, payload: Map<String, Any?>) {
        val response = WebSocketResponse("chat_status_update", payload)
        val messageText = objectMapper.writeValueAsString(response)

        val sessions = userSessions[userId]
        if (sessions.isNullOrEmpty()) {
            logger.debug("No sessions found for user $userId")
            return
        }

        sessions.forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(TextMessage(messageText))
                    logger.debug("Sent chat status update to user $userId via session ${session.id}")
                }
            } catch (e: Exception) {
                logger.error("Failed to send chat status update to session ${session.id}", e)
            }
        }
    }

    /**
     * 发送任意 chat 类型的原始 payload（data 可以是 map 或 DTO），用于 Kafka 消费者调用
     */
    fun sendRawChatPayload(userId: Long, payload: Map<String, Any?>) {
        val wrapper = mapOf("type" to "message", "payload" to payload)
        val messageText = objectMapper.writeValueAsString(wrapper)

        val sessions = userSessions[userId]
        if (sessions.isNullOrEmpty()) return

        sessions.forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(TextMessage(messageText))
                }
            } catch (e: Exception) {
                logger.error("Failed to send raw chat payload to session ${session.id}", e)
            }
        }
    }

    /**
     * 发送在线状态更新
     */
    fun broadcastOnlineStatus(userId: Long, status: String) {
        val onlineStatusMessage = OnlineStatusMessage(
            userId = userId,
            status = status
        )

        val response = WebSocketResponse.message(onlineStatusMessage)
        val messageText = objectMapper.writeValueAsString(response)

        // 广播给所有在线用户（可以优化为只广播给好友）
        userSessions.values.flatten().forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(TextMessage(messageText))
                }
            } catch (e: Exception) {
                logger.error("Failed to broadcast online status to session ${session.id}", e)
            }
        }
    }

    /**
     * 发送心跳响应
     */
    fun sendHeartbeatResponse(session: WebSocketSession, userId: Long) {
        val heartbeatMessage = HeartbeatMessage(userId = userId)
        val response = WebSocketResponse.message(heartbeatMessage)
        val messageText = objectMapper.writeValueAsString(response)

        try {
            if (session.isOpen) {
                session.sendMessage(TextMessage(messageText))
            }
        } catch (e: Exception) {
            logger.error("Failed to send heartbeat response to session ${session.id}", e)
        }
    }

    /**
     * 检查用户是否在线
     */
    fun isUserOnline(userId: Long): Boolean {
        return userSessions[userId]?.any { it.isOpen } == true
    }

    /**
     * 获取在线用户数量
     */
    fun getOnlineUserCount(): Int {
        return userSessions.size
    }

    /**
     * 从消息ID列表中找到发送者ID（简化实现，实际应该从数据库查询）
     */
    private fun findSenderIdFromMessageIds(messageIds: List<Long>): Long? {
        // 这里应该从数据库查询消息的发送者
        // 暂时返回null，实际实现需要注入MessageRepository
        return null
    }

    /**
     * 清理无效的会话
     */
    fun cleanupInvalidSessions() {
        val invalidSessions = mutableListOf<WebSocketSession>()

        userSessions.values.forEach { sessions ->
            sessions.forEach { session ->
                if (!session.isOpen) {
                    invalidSessions.add(session)
                }
            }
        }

        invalidSessions.forEach { session ->
            removeUserSession(session)
        }

        if (invalidSessions.isNotEmpty()) {
            logger.info("Cleaned up ${invalidSessions.size} invalid WebSocket sessions")
        }
    }
}