package com.tiktok.chat.websocket

import com.fasterxml.jackson.databind.ObjectMapper
import com.tiktok.chat.dto.*
import com.tiktok.chat.service.MessageService
import com.tiktok.chat.service.WebSocketService
import com.tiktok.chat.service.WebSocketSessionManager
import com.tiktok.chat.feign.UserFeignClient
import com.tiktok.chat.service.FollowService
import com.tiktok.chat.service.OnlineStatusChangeEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.context.annotation.Lazy
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.TextWebSocketHandler
import java.util.concurrent.ConcurrentHashMap

/**
 * 聊天WebSocket处理器
 */
@Component
open class ChatWebSocketHandler(
    private val messageService: MessageService,
    private val objectMapper: ObjectMapper,
    private val userFeignClient: UserFeignClient,
    private val webSocketService: WebSocketService,
    private val jdbcTemplate: JdbcTemplate
) : TextWebSocketHandler() {

    private val logger = LoggerFactory.getLogger(ChatWebSocketHandler::class.java)

    // 存储会话的认证信息
    private val sessionAuthMap = ConcurrentHashMap<String, Long>()
    // 映射 userId -> WebSocketSession 集合，便于向某个用户的所有会话广播消息
    private val userSessions = ConcurrentHashMap<Long, MutableSet<WebSocketSession>>()

    override fun afterConnectionEstablished(session: WebSocketSession) {
        logger.info("WebSocket connection established: ${session.id}")

        // 解析用户认证信息（从查询参数或Header中获取）
        val userId = extractUserId(session)
        if (userId != null) {
            sessionAuthMap[session.id] = userId
            // 将 session 加入 userSessions 映射
            userSessions.compute(userId) { _, set ->
                val s = set ?: ConcurrentHashMap.newKeySet<WebSocketSession>()
                s.add(session)
                s
            }

            // 添加到全局WebSocketSessionManager
            WebSocketSessionManager.addSession(userId, session)

            // 发送连接成功响应
            sendMessage(session, WebSocketResponse.success(mapOf("message" to "Connected successfully")))
        } else {
            logger.warn("Failed to authenticate WebSocket connection: ${session.id}")
            session.close(CloseStatus.BAD_DATA.withReason("Authentication failed"))
        }
    }

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        logger.info("WebSocket connection closed: ${session.id}, status: $status")
        val removedUser = sessionAuthMap.remove(session.id)
        if (removedUser != null) {
            userSessions[removedUser]?.let { set ->
                set.remove(session)
                if (set.isEmpty()) userSessions.remove(removedUser)
            }

            // 从全局WebSocketSessionManager中移除
            WebSocketSessionManager.removeSession(removedUser, session)
        }
    }

    override fun handleTextMessage(session: WebSocketSession, message: TextMessage) {
        try {
            val userId = sessionAuthMap[session.id] ?: run {
                sendError(session, "AUTH_ERROR", "User not authenticated")
                return
            }

            val payload = message.payload
            val webSocketMessage = objectMapper.readValue(payload, WebSocketMessage::class.java)

            when (webSocketMessage) {
                is ChatMessage -> handleChatMessage(userId, webSocketMessage, session)
                is HeartbeatMessage -> handleHeartbeatMessage(userId, session)
                is ReadMessage -> handleReadMessage(userId, webSocketMessage, session)
                else -> sendError(session, "UNKNOWN_MESSAGE_TYPE", "Unknown message type")
            }

        } catch (e: Exception) {
            logger.error("Error handling WebSocket message", e)
            sendError(session, "MESSAGE_PROCESS_ERROR", "Failed to process message: ${e.message}")
        }
    }

    /**
     * 处理心跳消息
     */
    private fun handleHeartbeatMessage(userId: Long, session: WebSocketSession) {
        // 简单响应心跳
        sendMessage(session, WebSocketResponse.success(mapOf("type" to "heartbeat_ack")))
    }

    /**
     * 处理已读消息
     */
    private fun handleReadMessage(userId: Long, readMessage: ReadMessage, session: WebSocketSession) {
        logger.info("Processing read receipt: reader ${readMessage.readerId} read messages ${readMessage.messageIds} from sender ${readMessage.senderId}")

        try {
            // 验证用户权限：只有消息的接收者才能发送已读回执
            if (readMessage.readerId != userId) {
                sendError(session, "PERMISSION_DENIED", "You can only send read receipts for messages sent to you")
                return
            }

            // 更新数据库中的消息已读状态
            val updatedCount = messageService.markMessagesAsRead(readMessage.messageIds, readMessage.readerId)
            logger.info("Marked $updatedCount messages as read")

            // 广播已读回执给发送者
            webSocketService.sendReadNotification(readMessage.readerId, readMessage.messageIds)

            // 发送成功响应
            sendMessage(session, WebSocketResponse.success(mapOf(
                "type" to "read_ack",
                "updatedCount" to updatedCount
            )))

        } catch (e: Exception) {
            logger.error("Failed to process read message", e)
            sendError(session, "READ_PROCESS_ERROR", "Failed to process read receipt: ${e.message}")
        }
    }

    // 简化版本：暂时允许所有已认证用户发送消息

    /**
     * 处理聊天消息
     */
    private fun handleChatMessage(userId: Long, chatMessage: ChatMessage, session: WebSocketSession) {
        try {
            // 验证发送者身份
            if (chatMessage.senderId != userId) {
                sendError(session, "AUTH_ERROR", "Sender ID mismatch")
                return
            }

            // 如果是商家-用户会话，则保存到 merchant_messages 表
            // 准备可选的 payload 字段（当为商家消息时填充）
            var merchantUserIdForPayload: Long? = null
            var senderIsMerchantForPayload: Boolean? = null
            val saved = if (chatMessage.isMerchant) {
                // Strictly resolve which side is merchant:
                // - If receiver maps to a store (user_id or store id), treat receiver as merchant.
                // - Else if sender maps to a store, treat sender as merchant.
                // - Otherwise this is not a merchant-user conversation; fall back to non-merchant path.
                var actualUserId = chatMessage.senderId
                var actualMerchantUserId: Long? = null

                fun resolveStoreOwner(candidate: Long): Long? {
                    return try {
                        val cnt = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM stores WHERE user_id = ? OR id = ?", Int::class.java, candidate, candidate) ?: 0
                        if (cnt > 0) {
                            // prefer returning the owner user_id when available
                            try {
                                val owner = jdbcTemplate.queryForObject("SELECT user_id FROM stores WHERE user_id = ? OR id = ? LIMIT 1", Long::class.java, candidate, candidate)
                                owner ?: candidate
                            } catch (_: Exception) { candidate }
                        } else null
                    } catch (_: Exception) { null }
                }

                val ownerForReceiver = resolveStoreOwner(chatMessage.receiverId)
                if (ownerForReceiver != null) {
                    actualMerchantUserId = ownerForReceiver
                    actualUserId = chatMessage.senderId
                } else {
                    val ownerForSender = resolveStoreOwner(chatMessage.senderId)
                    if (ownerForSender != null) {
                        actualMerchantUserId = ownerForSender
                        actualUserId = chatMessage.receiverId
                    } else {
                        // not actually a merchant-user conversation; still call sendMerchantMessage to keep behavior
                        actualMerchantUserId = null
                        actualUserId = chatMessage.senderId
                    }
                }

                // Determine senderIsMerchant on server-side (do not trust client flag)
                val serverDetectedSenderIsMerchant = (actualMerchantUserId != null && chatMessage.senderId == actualMerchantUserId)
                val resolvedSenderIsMerchant = serverDetectedSenderIsMerchant

                // record for payload and persist via service
                merchantUserIdForPayload = actualMerchantUserId
                senderIsMerchantForPayload = resolvedSenderIsMerchant

                messageService.sendMerchantMessage(
                    userId = actualUserId,
                    merchantUserId = actualMerchantUserId ?: chatMessage.receiverId,
                    senderIsMerchant = resolvedSenderIsMerchant,
                    actualSenderId = chatMessage.senderId,
                    content = chatMessage.content,
                    messageType = chatMessage.messageType,
                    clientMessageId = chatMessage.clientMessageId
                )
            } else {
                // 普通用户之间消息，保存到 messages 表
                val sendRequest = SendMessageRequest(
                    senderId = chatMessage.senderId,
                    receiverId = chatMessage.receiverId,
                    content = chatMessage.content,
                    messageType = chatMessage.messageType
                )
                messageService.sendMessage(sendRequest)
            }

            // 构建广播 payload
            // Build a STRICT, standardized payload. Fields and types:
            // - id: number
            // - senderId: number
            // - receiverId: number
            // - senderIsMerchant: boolean
            // - merchantUserId: number (0 if not applicable)
            // - senderAvatar: string|null (for merchant use stores.logo_url)
            // - content, messageType, isRead, readAt, createdAt, updatedAt
            val payload = mutableMapOf<String, Any?>(
                "id" to saved.id,
                "senderId" to saved.senderId,
                "receiverId" to saved.receiverId,
                // Ensure senderIsMerchant reflects server detection
                "senderIsMerchant" to (senderIsMerchantForPayload ?: false),
                "merchantUserId" to (merchantUserIdForPayload ?: 0L),
                "content" to saved.content,
                "messageType" to saved.messageType,
                "isRead" to saved.isRead,
                "readAt" to saved.readAt,
                "createdAt" to saved.createdAt,
                "updatedAt" to saved.updatedAt
            )
            chatMessage.clientMessageId?.let { payload["clientMessageId"] = it }

            // Attach canonical senderAvatar: prefer store.logo_url when sender is merchant;
            // otherwise prefer user's avatar. Ensure lookup completes before broadcasting.
            var senderAvatarForPayload: String? = null
            try {
                if ((senderIsMerchantForPayload ?: false) && merchantUserIdForPayload != null) {
                    try {
                        val logoSql = "SELECT logo_url FROM stores WHERE user_id = ? OR id = ? LIMIT 1"
                        val logoUrl = jdbcTemplate.queryForObject(logoSql, String::class.java, merchantUserIdForPayload, merchantUserIdForPayload)
                        if (!logoUrl.isNullOrBlank()) senderAvatarForPayload = logoUrl
                    } catch (_: Exception) { senderAvatarForPayload = null }
                }

                if (senderAvatarForPayload == null) {
                    try {
                        // fallback: read avatar from users table directly (avoid new remote call)
                        val avatarSql = "SELECT avatar FROM users WHERE id = ? LIMIT 1"
                        val avatar = jdbcTemplate.queryForObject(avatarSql, String::class.java, saved.senderId)
                        if (!avatar.isNullOrBlank()) senderAvatarForPayload = avatar
                    } catch (_: Exception) { senderAvatarForPayload = null }
                }
            } catch (_: Exception) { senderAvatarForPayload = null }
            payload["senderAvatar"] = senderAvatarForPayload

            // 广播给接收者和发送者（避免向同一会话重复广播多次，由 WebSocketSessionManager 管理每个 user 的 sessions）
            broadcastMessageToUser(saved.receiverId, payload)
            if (saved.senderId != saved.receiverId) broadcastMessageToUser(saved.senderId, payload)

            // 如果这是商家消息，额外广播一个 message_page_update 事件，包含 merchant/owner 信息，
            // 以便移动端/前端能识别并刷新商家相关的未读徽章（ContactFragment / StoreActivity）
            try {
                if ((senderIsMerchantForPayload == true) || (merchantUserIdForPayload != null)) {
                    // Compose richer payload including userId and recomputed unread counts so web clients can update badges.
                    val targetUserId = saved.receiverId
                    val merchantIdVal = (merchantUserIdForPayload ?: 0L)
                    val updatePayloadBuilder = mutableMapOf<String, Any?>(
                        "updateType" to "merchant_message",
                        "merchantUserId" to merchantIdVal,
                        "userId" to targetUserId,
                        "lastMessageContent" to saved.content,
                        "lastMessageTime" to saved.createdAt.toString(),
                        "timestamp" to java.time.LocalDateTime.now().toString()
                    )

                    try {
                        val unreadForMerchantSql = "SELECT COUNT(*) FROM merchant_messages WHERE user_id = ? AND merchant_user_id = ? AND sender_is_merchant = 0 AND is_read = 0"
                        val unreadForUserSql = "SELECT COUNT(*) FROM merchant_messages WHERE user_id = ? AND merchant_user_id = ? AND sender_is_merchant = 1 AND is_read = 0"
                        val unreadForMerchant = try { jdbcTemplate.queryForObject(unreadForMerchantSql, Int::class.java, targetUserId, merchantIdVal) ?: 0 } catch (_: Exception) { 0 }
                        val unreadForUser = try { jdbcTemplate.queryForObject(unreadForUserSql, Int::class.java, targetUserId, merchantIdVal) ?: 0 } catch (_: Exception) { 0 }
                        updatePayloadBuilder["unreadCountMerchant"] = unreadForMerchant
                        updatePayloadBuilder["unreadCountUser"] = unreadForUser
                    } catch (e: Exception) {
                        logger.warn("Failed to compute unread counts for update payload: ${e.message}")
                    }

                    val updatePayload = updatePayloadBuilder.toMap()

                    // notify the recipient (consumer) to refresh message page / unread counts
                    broadcastToUser(saved.receiverId, updatePayload, "message_page_update")
                    // also notify the merchant owner (if resolved) so merchant web clients can update badges immediately
                    if (merchantUserIdForPayload != null && merchantUserIdForPayload > 0) {
                        broadcastToUser(merchantUserIdForPayload, updatePayload, "message_page_update")
                    }
                }
            } catch (e: Exception) {
                logger.warn("Failed to broadcast message_page_update for merchant message", e)
            }

            // 回复发送者持久化成功
            sendMessage(session, WebSocketResponse.success(mapOf(
                "messageId" to saved.id,
                "timestamp" to saved.createdAt,
                "clientMessageId" to chatMessage.clientMessageId
            )))

            logger.info("Chat message sent from ${chatMessage.senderId} to ${chatMessage.receiverId}")

        } catch (e: Exception) {
            logger.error("Failed to send chat message", e)
            sendError(session, "SEND_MESSAGE_ERROR", "Failed to send message: ${e.message}")
        }
    }

    /**
     * 将任意 payload 按照 websocket 协议封装并发送给某个用户的所有打开会话
     */
    fun broadcastMessageToUser(userId: Long, payload: Any) {
        val sessions = userSessions[userId] ?: return
        val wrapper = mapOf("type" to "message", "data" to payload)
        try {
            val text = objectMapper.writeValueAsString(wrapper)
            sessions.forEach { s ->
                try {
                    if (s.isOpen) s.sendMessage(TextMessage(text))
                } catch (e: Exception) {
                    logger.warn("Failed to send broadcast message to session ${s.id}", e)
                }
            }
        } catch (e: Exception) {
            logger.error("Failed to serialize broadcast payload", e)
        }
    }


    /**
     * 从WebSocket会话中提取和验证用户ID
     */
    private fun extractUserId(session: WebSocketSession): Long? {
        return try {
            // 从查询参数获取用户ID和token（例如: ws://host/ws/chat?userId=123&token=xxx）
            val query = session.uri?.query
            if (query != null) {
                val params = query.split("&").associate {
                    val (key, value) = it.split("=", limit = 2)
                    key to value
                }

                val userId = params["userId"]?.toLongOrNull()
                val token = params["token"]

                // 如果提供了token，则验证token
                if (token != null && userId != null) {
                    // 这里可以添加JWT token验证逻辑
                    // 暂时只检查token是否存在且不为空
                    if (token.isNotBlank()) {
                        logger.info("WebSocket authenticated with token for user: $userId")
                        return userId
                    }
                }

                // 如果没有token，只返回userId（开发环境）
                logger.warn("WebSocket connection without token for user: $userId")
                return userId
            } else {
                null
            }
        } catch (e: Exception) {
            logger.warn("Failed to extract user ID from session", e)
            null
        }
    }

    /**
     * 发送消息到指定会话
     */
    private fun sendMessage(session: WebSocketSession, response: WebSocketResponse) {
        try {
            if (session.isOpen) {
                val messageText = objectMapper.writeValueAsString(response)
                session.sendMessage(TextMessage(messageText))
            }
        } catch (e: Exception) {
            logger.error("Failed to send message to session ${session.id}", e)
        }
    }

    /**
     * 发送错误消息
     */
    private fun sendError(session: WebSocketSession, errorCode: String, errorMessage: String) {
        val errorResponse = WebSocketResponse.error(errorCode, errorMessage)
        sendMessage(session, errorResponse)
    }

    /**
     * 推送用户关系变化通知
     */
    fun notifyUserRelationChange(targetUserId: Long, relationType: String, affectedUserId: Long) {
        logger.debug("Notifying user $targetUserId about relation change: $relationType with user $affectedUserId")

        val payload = mapOf(
            "targetUserId" to affectedUserId,
            "relationType" to relationType,
            "timestamp" to java.time.LocalDateTime.now().toString()
        )

        broadcastToUser(targetUserId, payload, "user_relation_changed")
    }

    /**
     * 推送新聊天可用通知（当有新用户发送第一条消息时）
     */
    fun notifyNewChatAvailable(targetUserId: Long, senderId: Long, messageContent: String) {
        logger.info("Notifying user $targetUserId about new chat from user $senderId")

        val payload = mapOf(
            "senderId" to senderId,
            "messageContent" to messageContent,
            "timestamp" to java.time.LocalDateTime.now().toString()
        )

        broadcastToUser(targetUserId, payload, "new_chat_available")
    }

    /**
     * 推送聊天请求通知
     */
    fun notifyChatRequestReceived(targetUserId: Long, requesterId: Long) {
        logger.info("Notifying user $targetUserId about chat request from user $requesterId")

        val payload = mapOf(
            "requesterId" to requesterId,
            "timestamp" to java.time.LocalDateTime.now().toString()
        )

        broadcastToUser(targetUserId, payload, "chat_request_received")
    }

    /**
     * 推送消息页面数据更新通知（当需要刷新整个消息页面时）
     */
    fun notifyMessagePageUpdate(targetUserId: Long, updateType: String = "general", merchantUserId: Long? = null, storeId: Long? = null) {
        logger.debug("=== NOTIFY MESSAGE PAGE UPDATE ===")
        logger.debug("Notifying user $targetUserId about message page update: $updateType merchantUserId=$merchantUserId storeId=$storeId")

        val payloadBuilder = mutableMapOf<String, Any?>(
            "updateType" to updateType,
            "timestamp" to java.time.LocalDateTime.now().toString()
        )
        if (merchantUserId != null) payloadBuilder["merchantUserId"] = merchantUserId
        if (storeId != null) payloadBuilder["storeId"] = storeId

        // If we have both targetUserId (consumer) and merchantUserId, recompute unread counts for that pair
        if (merchantUserId != null) {
            try {
                val unreadForMerchantSql = "SELECT COUNT(*) FROM merchant_messages WHERE user_id = ? AND merchant_user_id = ? AND sender_is_merchant = 0 AND is_read = 0"
                val unreadForUserSql = "SELECT COUNT(*) FROM merchant_messages WHERE user_id = ? AND merchant_user_id = ? AND sender_is_merchant = 1 AND is_read = 0"
                val unreadForMerchant = try { jdbcTemplate.queryForObject(unreadForMerchantSql, Int::class.java, targetUserId, merchantUserId) ?: 0 } catch (_: Exception) { 0 }
                val unreadForUser = try { jdbcTemplate.queryForObject(unreadForUserSql, Int::class.java, targetUserId, merchantUserId) ?: 0 } catch (_: Exception) { 0 }
                payloadBuilder["userId"] = targetUserId
                payloadBuilder["unreadCountMerchant"] = unreadForMerchant
                payloadBuilder["unreadCountUser"] = unreadForUser
            } catch (e: Exception) {
                logger.warn("Failed to compute unread counts for notifyMessagePageUpdate: ${e.message}")
            }
        }

        val payload = payloadBuilder.toMap()

        logger.debug("Payload: $payload")
        logger.debug("Checking user sessions for user $targetUserId")
        val userSessions = userSessions[targetUserId]
        logger.debug("User $targetUserId has ${userSessions?.size ?: 0} active sessions")

        broadcastToUser(targetUserId, payload, "message_page_update")
        // also notify merchant owner if provided so merchant web clients can update badges
        if (merchantUserId != null && merchantUserId > 0) {
            broadcastToUser(merchantUserId, payload, "message_page_update")
        }

        logger.debug("=== END NOTIFY MESSAGE PAGE UPDATE ===")
    }

    /**
     * 广播消息到指定用户的增强版本，支持自定义消息类型
     */
    fun broadcastToUser(userId: Long, payload: Any, messageType: String) {
        logger.debug("=== BROADCAST TO USER ===")
        logger.debug("Broadcasting to user $userId, messageType: $messageType")

        val sessions = userSessions[userId]
        if (sessions == null) {
            logger.warn("No sessions found for user $userId")
            return
        }

        logger.debug("Found ${sessions.size} sessions for user $userId")

        val wrapper = mapOf("type" to messageType, "payload" to payload, "data" to payload)
        try {
            val text = objectMapper.writeValueAsString(wrapper)
            logger.debug("Message to send: $text")

            var sentCount = 0
            sessions.forEach { s ->
                try {
                    if (s.isOpen) {
                        s.sendMessage(TextMessage(text))
                        sentCount++
                        logger.debug("Sent message to session ${s.id}")
                    } else {
                        logger.warn("Session ${s.id} is not open")
                    }
                } catch (e: Exception) {
                    logger.warn("Failed to send broadcast message to session ${s.id}", e)
                }
            }
            logger.debug("Successfully sent message to $sentCount sessions")
        } catch (e: Exception) {
            logger.error("Failed to serialize broadcast payload", e)
        }
        logger.debug("=== END BROADCAST TO USER ===")
    }
}