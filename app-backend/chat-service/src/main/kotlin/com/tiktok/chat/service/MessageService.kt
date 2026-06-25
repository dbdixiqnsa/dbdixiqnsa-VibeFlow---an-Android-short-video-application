package com.tiktok.chat.service

import com.tiktok.chat.dto.MessageDto
import com.tiktok.chat.dto.MessagesResponse
import com.tiktok.chat.dto.SendMessageRequest
import com.tiktok.chat.entity.ChatStatus
import com.tiktok.chat.entity.ChatStatusType
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.context.annotation.Lazy
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.jdbc.support.KeyHolder
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import java.sql.PreparedStatement
import java.sql.Statement
import java.sql.Types
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/**
 * WebSocket会话管理器 - 避免Spring依赖注入问题
 */
object WebSocketSessionManager {
    private val logger = LoggerFactory.getLogger(WebSocketSessionManager::class.java)
    private val userSessions = ConcurrentHashMap<Long, MutableSet<WebSocketSession>>()

    fun addSession(userId: Long, session: WebSocketSession) {
        userSessions.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }.add(session)
        logger.debug("Added WebSocket session for user $userId")
    }

    fun removeSession(userId: Long, session: WebSocketSession) {
        userSessions[userId]?.remove(session)
        if (userSessions[userId]?.isEmpty() == true) {
            userSessions.remove(userId)
        }
        logger.debug("Removed WebSocket session for user $userId")
    }

    fun broadcastToUser(userId: Long, payload: Any, messageType: String) {
        val sessions = userSessions[userId]
        if (sessions.isNullOrEmpty()) {
            logger.debug("No WebSocket sessions found for user $userId")
            return
        }

        val wrapper = mapOf("type" to messageType, "payload" to payload, "data" to payload)
        val objectMapper = ObjectMapper() // 创建新的ObjectMapper实例
        val messageText = objectMapper.writeValueAsString(wrapper)

        var sentCount = 0
        sessions.forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(TextMessage(messageText.toString()))
                    sentCount++
                }
            } catch (e: Exception) {
                logger.error("Failed to send message to session ${session.id}", e)
            }
        }

        logger.info("Broadcasted $messageType to $sentCount sessions for user $userId")
    }
}

/**
 * 消息服务 - 直接使用JDBC操作数据库
 */
@Service
open class MessageService(
    private val jdbcTemplate: JdbcTemplate,
    private val eventPublisher: ApplicationEventPublisher
) {
    private val logger = LoggerFactory.getLogger(MessageService::class.java)

    /**
     * 发送消息
     */
    fun sendMessage(request: SendMessageRequest): MessageDto {
        val now = LocalDateTime.now()

        // 检查是否是第一次聊天
        val isFirstChat = isFirstChatBetweenUsers(request.senderId, request.receiverId)

        // 检查聊天状态，只有CONFIRMED状态才能发送消息（特殊处理REJECTED状态）
        if (!isFirstChat) {
            // 如果不是第一次聊天，检查聊天状态
            val chatStatus = getChatStatus(request.senderId, request.receiverId)
            if (chatStatus != null) {
                when (chatStatus.status) {
                    ChatStatusType.REJECTED -> {
                        // 检查当前用户是否是拒绝的发起者(other_user_id)，如果是，则允许发送消息并恢复聊天状态
                        if (chatStatus.otherUserId == request.senderId) {
                            // 当前用户是拒绝发起者，允许发送消息，并将在下面更新状态为CONFIRMED
                            logger.info("Reject initiator ${request.senderId} is sending message to resume chat with ${request.receiverId}")
                        } else {
                            // 当前用户是被拒绝者，无法发送消息
                            throw IllegalStateException("对方已拒绝聊天，无法发送消息")
                        }
                    }
                    ChatStatusType.BLOCKED -> throw IllegalStateException("对方已被拉黑，无法发送消息")
                    ChatStatusType.CONFIRMED -> {} // 可以发送消息
                    ChatStatusType.MUTUAL -> {} // 互关用户可以直接发送消息
                    ChatStatusType.PENDING -> {
                        // 如果是互关，自动确认聊天
                        val isMutualFollow = isMutualFollow(request.senderId, request.receiverId)
                        if (isMutualFollow) {
                            logger.info("Mutual follow detected for PENDING chat, auto-confirming chat between ${request.senderId} and ${request.receiverId}")
                        } else {
                            throw IllegalStateException("聊天尚未确认，无法发送消息")
                        }
                    }
                    else -> throw IllegalStateException("聊天尚未确认，无法发送消息")
                }
            }
        }

        // 检查发送者是否被接收者拉黑
        if (isUserBlocked(request.receiverId, request.senderId)) {
            throw IllegalStateException("您已被对方拉黑，无法发送消息")
        }

        // 检查是否互关，如果互关直接可以发送消息
        val isMutualFollow = isMutualFollow(request.senderId, request.receiverId)
        if (isMutualFollow && isFirstChat) {
            logger.info("Mutual follow detected, allowing direct chat between ${request.senderId} and ${request.receiverId}")
        }

        // 使用JDBC插入消息
        val keyHolder: KeyHolder = GeneratedKeyHolder()
        val sql = """
            INSERT INTO messages (sender_id, receiver_id, content, message_type, video_id, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()

        jdbcTemplate.update({ connection ->
            val ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
            ps.setLong(1, request.senderId)
            ps.setLong(2, request.receiverId)
            ps.setString(3, request.content)
            ps.setInt(4, request.messageType)
            if (request.videoId != null) {
                ps.setLong(5, request.videoId)
            } else {
                ps.setNull(5, Types.BIGINT)
            }
            ps.setObject(6, now)
            ps.setObject(7, now)
            ps
        }, keyHolder)

        val messageId = keyHolder.key?.toLong() ?: throw RuntimeException("Failed to get generated message ID")

        // 更新或创建聊天会话
        updateChatSession(messageId, request.senderId, request.receiverId, request.content, now)

        // 更新聊天状态
        if (isFirstChat) {
            if (isMutualFollow) {
                // 互关关系，直接创建MUTUAL状态
                createMutualChatStatus(request.senderId, request.receiverId, request.content, now)
                logger.info("Created MUTUAL chat status for mutual follow: ${request.senderId} <-> ${request.receiverId}")
            } else {
                // 非互关关系，创建PENDING状态
                createPendingChatStatus(request.senderId, request.receiverId, request.content, now)
                logger.info("Created PENDING chat status for first chat: ${request.senderId} -> ${request.receiverId}")
            }
        } else {
            // 检查是否需要恢复拒绝状态的聊天
            val chatStatus = getChatStatus(request.senderId, request.receiverId)
            if (chatStatus != null && chatStatus.status == ChatStatusType.REJECTED && chatStatus.otherUserId == request.senderId) {
                // 当前用户是拒绝发起者(other_user_id)，发送消息恢复聊天，将状态更新为CONFIRMED
                confirmChat(request.senderId, request.receiverId)
                logger.info("Reject initiator ${request.senderId} resumed chat with ${request.receiverId} by sending message")
            } else if (chatStatus != null && chatStatus.status == ChatStatusType.PENDING) {
                // PENDING状态的聊天，如果是互关则自动确认
                val isMutualFollow = isMutualFollow(request.senderId, request.receiverId)
                if (isMutualFollow) {
                    confirmChat(request.senderId, request.receiverId)
                    logger.info("Auto-confirmed PENDING chat for mutual follow: ${request.senderId} <-> ${request.receiverId}")
                } else {
                    // 非互关，增加消息计数但保持PENDING状态
                    incrementChatStatusCount(request.senderId, request.receiverId)
                }
            } else {
                // 正常增加消息计数
                incrementChatStatusCount(request.senderId, request.receiverId)
            }
        }

        val messageDto = MessageDto(
            id = messageId,
            senderId = request.senderId,
            receiverId = request.receiverId,
            content = request.content,
            messageType = request.messageType,
            videoId = request.videoId,
            isRead = false,
            readAt = null,
            createdAt = now,
            updatedAt = now
        )

        // 如果是第一次聊天，发布新聊天事件
        if (isFirstChat) {
            eventPublisher.publishEvent(NewChatEvent(request.senderId, request.receiverId, request.content))
            logger.info("Published new chat event: sender ${request.senderId} -> receiver ${request.receiverId}")
        }

        // 每次发送消息都发布新消息通知事件（用于实时更新消息页面）
        eventPublisher.publishEvent(NewMessageEvent(request.senderId, request.receiverId, request.content, merchantUserId = null, storeId = null))
        logger.info("Published new message event: sender ${request.senderId} -> receiver ${request.receiverId}")

        return messageDto
    }

    /**
     * 发送商家-用户消息（存入 merchant_messages 表，维护 merchant_chat_sessions）
     * senderId: 可以是普通用户ID或商家后台用户ID（需要通过 senderIsMerchant 标识发送者类型）
     */
    /**
     * 发送商家-用户消息（存入 merchant_messages 表，维护 merchant_chat_sessions）
     * @param userId 普通用户ID（消费者）
     * @param merchantUserId 商家后台用户ID
     * @param senderIsMerchant 发送者是否为商家
     * @param actualSenderId 实际发送者ID（可能等于 userId 或 merchantUserId）
     */
    fun sendMerchantMessage(userId: Long, merchantUserId: Long, senderIsMerchant: Boolean, actualSenderId: Long, content: String, messageType: Int = 1, clientMessageId: String? = null): MessageDto {
        val now = LocalDateTime.now()

        // 插入到 merchant_messages 表
        val keyHolder: KeyHolder = GeneratedKeyHolder()
        val sql = """
            INSERT INTO merchant_messages (user_id, merchant_user_id, sender_is_merchant, content, message_type, client_message_id, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()

        jdbcTemplate.update({ connection ->
            val ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
            ps.setLong(1, userId)
            ps.setLong(2, merchantUserId)
            ps.setInt(3, if (senderIsMerchant) 1 else 0)
            ps.setString(4, content)
            ps.setInt(5, messageType)
            ps.setString(6, clientMessageId)
            ps.setObject(7, now)
            ps.setObject(8, now)
            ps
        }, keyHolder)

        val messageId = keyHolder.key?.toLong() ?: throw RuntimeException("Failed to get generated merchant message ID")

        // 记录日志以便诊断 userId/merchantUserId 的正确性
        logger.info("Inserted merchant_message id=$messageId userId=$userId merchantUserId=$merchantUserId senderIsMerchant=$senderIsMerchant content=${content.take(64)}")

        // 更新或创建商家会话
        updateMerchantChatSession(messageId, userId, merchantUserId, content, now, senderIsMerchant)

        val messageDto = MessageDto(
            id = messageId,
            // sender should be the actual sender id (merchant or user)
            senderId = actualSenderId,
            // receiver for merchant messages is the consumer userId
            receiverId = userId,
            content = content,
            messageType = messageType,
            isRead = false,
            readAt = null,
            createdAt = now,
            updatedAt = now
        )

        // 发布事件 — 延后到解析 resolvedMerchantUserIdForBroadcast 之后再发布（因为需要该变量）

        // Immediately broadcast standardized payload to relevant WebSocket sessions.
        // Ensure merchantUserId refers to an owner user_id (not a store id). If merchantUserId doesn't map to a user, try to map from stores table.
        var resolvedMerchantUserIdForBroadcast = merchantUserId
        try {
            val userCheckSql = "SELECT COUNT(*) FROM users WHERE id = ?"
            val cntUser = jdbcTemplate.queryForObject(userCheckSql, Int::class.java, resolvedMerchantUserIdForBroadcast) ?: 0
            if (cntUser == 0) {
                val ownerSql = "SELECT user_id FROM stores WHERE id = ?"
                val owner = try {
                    jdbcTemplate.queryForObject(ownerSql, Long::class.java, resolvedMerchantUserIdForBroadcast)
                } catch (e: Exception) {
                    null
                }
                if (owner != null) {
                    resolvedMerchantUserIdForBroadcast = owner
                }
            }
        } catch (e: Exception) {
            logger.warn("Failed to resolve merchantUserId mapping for broadcast: ${e.message}")
        }

        // 发布事件 — 使用实际的 receiverId（消费者 userId），并携带解析后的 merchantUserId 以便广播带上商家信息
        try {
            eventPublisher.publishEvent(NewMessageEvent(actualSenderId, messageDto.receiverId, content, merchantUserId = resolvedMerchantUserIdForBroadcast, storeId = null))
            logger.info("Published new message event for merchant message: sender ${actualSenderId} -> receiver ${messageDto.receiverId} merchantUserId=$resolvedMerchantUserIdForBroadcast")
        } catch (e: Exception) {
            logger.warn("Failed to publish NewMessageEvent for merchant message", e)
        }

        // Prefer store logo_url as merchant avatar when available. Use server-side detection
        // of whether the sender is the merchant owner to decide which avatar to fetch.
        var senderAvatarForPayload: String? = null
        try {
            val senderIsMerchantForPayload = (messageDto.senderId == resolvedMerchantUserIdForBroadcast)
            if (senderIsMerchantForPayload && resolvedMerchantUserIdForBroadcast != null) {
                try {
                    val logoSql = "SELECT logo_url FROM stores WHERE user_id = ? OR id = ? LIMIT 1"
                    val logo = jdbcTemplate.queryForObject(logoSql, String::class.java, resolvedMerchantUserIdForBroadcast, resolvedMerchantUserIdForBroadcast)
                    if (!logo.isNullOrBlank()) senderAvatarForPayload = logo
                } catch (_: Exception) { senderAvatarForPayload = null }
            }

            if (senderAvatarForPayload == null) {
                try {
                    val avatarSql = "SELECT avatar FROM users WHERE id = ? LIMIT 1"
                    val avatar = jdbcTemplate.queryForObject(avatarSql, String::class.java, messageDto.senderId)
                    if (!avatar.isNullOrBlank()) senderAvatarForPayload = avatar
                } catch (_: Exception) { senderAvatarForPayload = null }
            }
        } catch (_: Exception) { senderAvatarForPayload = null }

        // Serialize LocalDateTime fields to ISO strings to avoid requiring jackson-datatype-jsr310 on all runtimes.
        val payload = mapOf<String, Any?>(
            "id" to messageDto.id,
            "senderId" to messageDto.senderId,
            "receiverId" to messageDto.receiverId,
            "senderIsMerchant" to senderIsMerchant,
            "merchantUserId" to resolvedMerchantUserIdForBroadcast,
            "content" to messageDto.content,
            "messageType" to messageDto.messageType,
            "isRead" to messageDto.isRead,
            "readAt" to messageDto.readAt?.toString(),
            "createdAt" to messageDto.createdAt.toString(),
            "updatedAt" to messageDto.updatedAt.toString(),
            "clientMessageId" to clientMessageId,
            "senderAvatar" to senderAvatarForPayload
        )

        try {
            // Broadcast to all relevant parties: merchant owner, receiver (consumer), and sender.
            val targets = mutableSetOf<Long>()
            if (resolvedMerchantUserIdForBroadcast != null && resolvedMerchantUserIdForBroadcast > 0) targets.add(resolvedMerchantUserIdForBroadcast)
            if (messageDto.receiverId > 0) targets.add(messageDto.receiverId)
            if (messageDto.senderId > 0) targets.add(messageDto.senderId)

            // Log targets and payload for debugging consumer-side delivery issues
            try {
                logger.info("Broadcasting merchant message payload to targets=$targets payload=$payload")
            } catch (_: Exception) {}

            targets.forEach { uid ->
                try {
                    WebSocketSessionManager.broadcastToUser(uid, payload, "chat")
                } catch (inner: Exception) {
                    logger.warn("Failed to broadcast chat payload to user $uid: ${inner.message}")
                }
            }
        } catch (e: Exception) {
            logger.warn("Failed to broadcast merchant message payload: ${e.message}")
        }

        return messageDto
    }

    /**
     * 更新或创建商家-用户会话
     */
    private fun updateMerchantChatSession(messageId: Long, userId: Long, merchantUserId: Long, content: String, messageTime: LocalDateTime, senderIsMerchant: Boolean) {
        val existingSql = """
            SELECT id, user_id, merchant_user_id, unread_count_user, unread_count_merchant
            FROM merchant_chat_sessions
            WHERE user_id = ? AND merchant_user_id = ?
            LIMIT 1
        """.trimIndent()

        val existing = jdbcTemplate.query(existingSql, { rs, _ ->
            mapOf(
                "id" to rs.getLong("id"),
                "userId" to rs.getLong("user_id"),
                "merchantUserId" to rs.getLong("merchant_user_id"),
                "unreadUser" to rs.getInt("unread_count_user"),
                "unreadMerchant" to rs.getInt("unread_count_merchant")
            )
        }, userId, merchantUserId).firstOrNull()

        if (existing != null) {
            val sessionId = existing["id"] as Long
            val unreadUser = existing["unreadUser"] as Int
            val unreadMerchant = existing["unreadMerchant"] as Int

            // unread_count_user: number of messages the user hasn't read (increment when merchant sends)
            val newUnreadUser = if (senderIsMerchant) unreadUser + 1 else unreadUser
            // unread_count_merchant: number of messages the merchant hasn't read (increment when user sends)
            val newUnreadMerchant = if (!senderIsMerchant) unreadMerchant + 1 else unreadMerchant

            val updateSql = """
                UPDATE merchant_chat_sessions
                SET last_message_id = ?, last_message_content = ?, last_message_time = ?, unread_count_user = ?, unread_count_merchant = ?, updated_at = ?
                WHERE id = ?
            """.trimIndent()

            jdbcTemplate.update(updateSql, messageId, content, messageTime, newUnreadUser, newUnreadMerchant, LocalDateTime.now(), sessionId)
        } else {
            val insertSql = """
                INSERT INTO merchant_chat_sessions (user_id, merchant_user_id, last_message_id, last_message_content, last_message_time, unread_count_user, unread_count_merchant, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
            val initialUnreadUser = if (senderIsMerchant) 1 else 0
            val initialUnreadMerchant = if (!senderIsMerchant) 1 else 0
            jdbcTemplate.update(insertSql, userId, merchantUserId, messageId, content, messageTime, initialUnreadUser, initialUnreadMerchant, LocalDateTime.now(), LocalDateTime.now())
        }
    }

    /**
     * 获取两个用户之间的未读消息数量
     */
    fun getUnreadCountBetweenUsers(userId: Long, otherUserId: Long): Int {
        // Return only user-user messages unread (preserve legacy semantics).
        return getUnreadCountUserMessages(userId, otherUserId)
    }

    /**
     * Unread count for normal user-user messages only.
     */
    fun getUnreadCountUserMessages(userId: Long, otherUserId: Long): Int {
        val sql = """
            SELECT COUNT(*) FROM messages
            WHERE ((sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?))
            AND sender_id != ?
            AND is_read = false
        """.trimIndent()
        return jdbcTemplate.queryForObject(sql, Int::class.java, userId, otherUserId, otherUserId, userId, userId) ?: 0
    }

    /**
     * Unread count for merchant-user messages (merchant -> user).
     */
    fun getUnreadCountMerchantMessages(userId: Long, merchantUserId: Long): Int {
        val sql = """
            SELECT COUNT(*) FROM merchant_messages
            WHERE user_id = ? AND merchant_user_id = ? AND sender_is_merchant = 1 AND is_read = false
        """.trimIndent()
        return try {
            jdbcTemplate.queryForObject(sql, Int::class.java, userId, merchantUserId) ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /**
     * 获取用户的所有对话线程（用于消息页面显示）
     */
    fun getUserConversations(userId: Long, limit: Int = 15): List<Map<String, Any>> {
        val sql = """
            SELECT m.id, m.sender_id, m.receiver_id, m.content, m.message_type, m.is_read,
                   m.created_at, m.updated_at,
                   CASE WHEN m.sender_id = ? THEN m.receiver_id ELSE m.sender_id END as other_user_id
            FROM messages m
            INNER JOIN (
                SELECT LEAST(sender_id, receiver_id) as user1, GREATEST(sender_id, receiver_id) as user2,
                       MAX(id) as latest_message_id
                FROM messages
                WHERE sender_id = ? OR receiver_id = ?
                GROUP BY LEAST(sender_id, receiver_id), GREATEST(sender_id, receiver_id)
                ORDER BY MAX(created_at) DESC
                LIMIT ?
            ) latest ON m.id = latest.latest_message_id
            ORDER BY m.created_at DESC
        """.trimIndent()

        return jdbcTemplate.query(sql, { rs, _ ->
            mapOf(
                "id" to rs.getLong("id"),
                "senderId" to rs.getLong("sender_id"),
                "receiverId" to rs.getLong("receiver_id"),
                "content" to rs.getString("content"),
                "messageType" to rs.getInt("message_type"),
                "isRead" to rs.getBoolean("is_read"),
                "createdAt" to rs.getString("created_at"),
                "updatedAt" to rs.getString("updated_at"),
                "otherUserId" to rs.getLong("other_user_id")
            )
        }, userId, userId, userId, limit)
    }

    /**
     * 检查两个用户之间是否是第一次聊天
     */
    private fun isFirstChatBetweenUsers(userId1: Long, userId2: Long): Boolean {
        val sql = """
            SELECT COUNT(*) FROM messages
            WHERE (sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?)
        """.trimIndent()

        val count = jdbcTemplate.queryForObject(sql, Int::class.java, userId1, userId2, userId2, userId1)
        return count == 0
    }


    /**
     * 获取两个用户之间的对话
     */
    fun getConversation(
        userId1: Long,
        userId2: Long,
        page: Int = 0,
        size: Int = 20
    ): MessagesResponse {
        logger.info("getConversation called with JDBC")

        // 使用JDBC查询消息
        val sql = """
            SELECT id, sender_id, receiver_id, content, message_type, is_read, read_at, created_at, updated_at
            FROM messages
            WHERE (sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?)
            ORDER BY created_at DESC
            LIMIT ? OFFSET ?
        """.trimIndent()

        val offset = page * size
        val messages = jdbcTemplate.query(sql, { rs, _ ->
            MessageDto(
                id = rs.getLong("id"),
                senderId = rs.getLong("sender_id"),
                receiverId = rs.getLong("receiver_id"),
                content = rs.getString("content"),
                messageType = rs.getInt("message_type"),
                isRead = rs.getBoolean("is_read"),
                readAt = rs.getTimestamp("read_at")?.toLocalDateTime(),
                createdAt = rs.getTimestamp("created_at").toLocalDateTime(),
                updatedAt = rs.getTimestamp("updated_at").toLocalDateTime()
            )
        }, userId1, userId2, userId2, userId1, size, offset)

        // 获取总数
        val countSql = """
            SELECT COUNT(*) FROM messages
            WHERE (sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?)
        """.trimIndent()

        val totalCount = jdbcTemplate.queryForObject(countSql, Long::class.java, userId1, userId2, userId2, userId1) ?: 0L

        return MessagesResponse(
            messages = messages,
            totalCount = totalCount,
            hasMore = (page + 1) * size < totalCount
        )
    }

    /**
     * 获取与用户存在聊天记录的所有用户ID（无论是发送还是接收）
     */
    fun getChattingUserIds(userId: Long): List<Long> {
        val sql = """
            SELECT DISTINCT
                CASE
                    WHEN sender_id = ? THEN receiver_id
                    ELSE sender_id
                END AS other_user_id
            FROM messages
            WHERE sender_id = ? OR receiver_id = ?
        """.trimIndent()

        val result = jdbcTemplate.query(sql, { rs, _ ->
            rs.getLong("other_user_id")
        }, userId, userId, userId)

        logger.debug("getChattingUserIds result for userId $userId: ${result.size} users")
        return result
    }

    /**
     * 更新或创建聊天会话
     */
    private fun updateChatSession(messageId: Long, senderId: Long, receiverId: Long, content: String, messageTime: LocalDateTime) {
        // 检查是否存在会话
        val existingSql = """
            SELECT id, user1_id, user2_id, unread_count_user1, unread_count_user2
            FROM chat_sessions
            WHERE (user1_id = ? AND user2_id = ?) OR (user1_id = ? AND user2_id = ?)
        """.trimIndent()

        val existingSession = jdbcTemplate.query(existingSql, { rs, _ ->
            mapOf(
                "id" to rs.getLong("id"),
                "user1Id" to rs.getLong("user1_id"),
                "user2Id" to rs.getLong("user2_id"),
                "unreadCountUser1" to rs.getInt("unread_count_user1"),
                "unreadCountUser2" to rs.getInt("unread_count_user2")
            )
        }, senderId, receiverId, receiverId, senderId).firstOrNull()

        if (existingSession != null) {
            // 更新现有会话
            val sessionId = existingSession["id"] as Long
            val user1Id = existingSession["user1Id"] as Long
            val user2Id = existingSession["user2Id"] as Long
            val unreadCountUser1 = existingSession["unreadCountUser1"] as Int
            val unreadCountUser2 = existingSession["unreadCountUser2"] as Int

            val newUnreadCountUser1 = if (user1Id == receiverId) unreadCountUser1 + 1 else unreadCountUser1
            val newUnreadCountUser2 = if (user2Id == receiverId) unreadCountUser2 + 1 else unreadCountUser2

            val updateSql = """
                UPDATE chat_sessions
                SET last_message_id = ?, last_message_content = ?, last_message_time = ?,
                    unread_count_user1 = ?, unread_count_user2 = ?, updated_at = ?
                WHERE id = ?
            """.trimIndent()

            jdbcTemplate.update(updateSql, messageId, content, messageTime, newUnreadCountUser1, newUnreadCountUser2, LocalDateTime.now(), sessionId)
        } else {
            // 创建新会话
            val insertSql = """
                INSERT INTO chat_sessions (user1_id, user2_id, last_message_id, last_message_content, last_message_time, unread_count_user2, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 1, ?, ?)
            """.trimIndent()

            jdbcTemplate.update(insertSql, senderId, receiverId, messageId, content, messageTime, LocalDateTime.now(), LocalDateTime.now())
        }
    }

    /**
     * 获取两个用户之间的最后一条消息
     */
    fun getLastMessageBetweenUsers(userId: Long, otherUserId: Long): MessageDto? {
        val sql = """
            SELECT id, sender_id, receiver_id, content, message_type, is_read, read_at, created_at, updated_at
            FROM messages
            WHERE (sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?)
            ORDER BY created_at DESC
            LIMIT 1
        """.trimIndent()

        return jdbcTemplate.query(sql, { rs, _ ->
            MessageDto(
                id = rs.getLong("id"),
                senderId = rs.getLong("sender_id"),
                receiverId = rs.getLong("receiver_id"),
                content = rs.getString("content"),
                messageType = rs.getInt("message_type"),
                isRead = rs.getBoolean("is_read"),
                readAt = rs.getTimestamp("read_at")?.toLocalDateTime(),
                createdAt = rs.getTimestamp("created_at").toLocalDateTime(),
                updatedAt = rs.getTimestamp("updated_at").toLocalDateTime()
            )
        }, userId, otherUserId, otherUserId, userId).firstOrNull()
    }

    /**
     * 获取聊天状态
     */
    fun getChatStatus(userId: Long, otherUserId: Long): ChatStatus? {
        val sql = """
            SELECT id, user_id, other_user_id, status, message_count, last_message_time, created_at, updated_at
            FROM chat_status
            WHERE (user_id = ? AND other_user_id = ?) OR (user_id = ? AND other_user_id = ?)
            LIMIT 1
        """.trimIndent()

        return jdbcTemplate.query(sql, { rs, _ ->
            ChatStatus(
                id = rs.getLong("id"),
                userId = rs.getLong("user_id"),
                otherUserId = rs.getLong("other_user_id"),
                status = ChatStatusType.valueOf(rs.getString("status")),
                messageCount = rs.getInt("message_count"),
                lastMessageTime = rs.getTimestamp("last_message_time")?.toLocalDateTime(),
                createdAt = rs.getTimestamp("created_at").toLocalDateTime(),
                updatedAt = rs.getTimestamp("updated_at").toLocalDateTime()
            )
        }, userId, otherUserId, otherUserId, userId).firstOrNull()
    }

    /**
     * 更新聊天状态计数
     */
    private fun updateChatStatusCount(userId: Long, otherUserId: Long, messageCount: Int) {
        val now = LocalDateTime.now()

        // 检查是否已存在聊天状态记录
        val existingSql = """
            SELECT id FROM chat_status
            WHERE (user_id = ? AND other_user_id = ?) OR (user_id = ? AND other_user_id = ?)
        """.trimIndent()

        val existingId = jdbcTemplate.query(existingSql, { rs, _ -> rs.getLong("id") },
            userId, otherUserId, otherUserId, userId).firstOrNull()

        if (existingId != null) {
            // 更新现有记录
            val updateSql = """
                UPDATE chat_status
                SET message_count = ?, last_message_time = ?, updated_at = ?
                WHERE id = ?
            """.trimIndent()
            jdbcTemplate.update(updateSql, messageCount, now, now, existingId)
        } else {
            // 创建新记录，默认状态为CONFIRMED（简化逻辑）
            val insertSql = """
                INSERT INTO chat_status (user_id, other_user_id, status, message_count, last_message_time, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
            jdbcTemplate.update(insertSql, userId, otherUserId, ChatStatusType.CONFIRMED.name, messageCount, now, now, now)
        }
    }

    /**
     * 创建PENDING状态的聊天记录（用于陌生人第一次发送消息）
     */
    private fun createPendingChatStatus(userId: Long, otherUserId: Long, messageContent: String, messageTime: LocalDateTime) {
        val sql = """
            INSERT INTO chat_status (user_id, other_user_id, status, message_count, last_message_time, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()
        jdbcTemplate.update(sql, userId, otherUserId, ChatStatusType.PENDING.name, 1, messageTime, messageTime, messageTime)
    }

    /**
     * 创建CONFIRMED状态的聊天记录（用于互关用户第一次发送消息）
     */
    private fun createConfirmedChatStatus(userId: Long, otherUserId: Long, messageContent: String, messageTime: LocalDateTime) {
        val sql = """
            INSERT INTO chat_status (user_id, other_user_id, status, message_count, last_message_time, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()
        jdbcTemplate.update(sql, userId, otherUserId, ChatStatusType.CONFIRMED.name, 1, messageTime, messageTime, messageTime)
    }

    /**
     * 创建MUTUAL状态的聊天记录（用于互关用户第一次发送消息）
     */
    private fun createMutualChatStatus(userId: Long, otherUserId: Long, messageContent: String, messageTime: LocalDateTime) {
        val sql = """
            INSERT INTO chat_status (user_id, other_user_id, status, message_count, last_message_time, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()
        jdbcTemplate.update(sql, userId, otherUserId, ChatStatusType.MUTUAL.name, 1, messageTime, messageTime, messageTime)
    }

    /**
     * 确认聊天请求
     */
    fun confirmChat(userId: Long, otherUserId: Long): Boolean {
        val now = LocalDateTime.now()
        val updateSql = """
            UPDATE chat_status
            SET status = ?, updated_at = ?
            WHERE (user_id = ? AND other_user_id = ?) OR (user_id = ? AND other_user_id = ?)
        """.trimIndent()

        val rowsAffected = jdbcTemplate.update(updateSql,
            ChatStatusType.CONFIRMED.name, now,
            userId, otherUserId, otherUserId, userId)

        if (rowsAffected > 0) {
            // 直接处理聊天状态更新事件，避免Spring依赖注入问题
            val event = ChatStatusUpdateEvent(userId, otherUserId, ChatStatusType.CONFIRMED.name)
            handleChatStatusUpdate(event)
            logger.info("Handled chat status update event: $userId confirmed chat with $otherUserId")
        }

        logger.info("Confirmed chat between $userId and $otherUserId, rows affected: $rowsAffected")
        return rowsAffected > 0
    }

    /**
     * 拒绝聊天请求
     */
    fun rejectChat(userId: Long, otherUserId: Long): Boolean {
        val now = LocalDateTime.now()
        val updateSql = """
            UPDATE chat_status
            SET status = ?, updated_at = ?
            WHERE (user_id = ? AND other_user_id = ?) OR (user_id = ? AND other_user_id = ?)
        """.trimIndent()

        val rowsAffected = jdbcTemplate.update(updateSql,
            ChatStatusType.REJECTED.name, now,
            userId, otherUserId, otherUserId, userId)

        if (rowsAffected > 0) {
            // 直接处理聊天状态更新事件，避免Spring依赖注入问题
            val event = ChatStatusUpdateEvent(userId, otherUserId, ChatStatusType.REJECTED.name)
            handleChatStatusUpdate(event)
            logger.info("Handled chat status update event: $userId rejected chat with $otherUserId")
        }

        logger.info("Rejected chat between $userId and $otherUserId, rows affected: $rowsAffected")
        return rowsAffected > 0
    }

    /**
     * 拉黑用户
     */
    fun blockUser(userId: Long, otherUserId: Long): Boolean {
        val now = LocalDateTime.now()

        // 检查是否已经拉黑
        val checkSql = """
            SELECT COUNT(*) FROM blacklist
            WHERE user_id = ? AND blocked_user_id = ?
        """.trimIndent()

        val existingCount = jdbcTemplate.queryForObject(checkSql, Int::class.java, userId, otherUserId) ?: 0

        if (existingCount > 0) {
            logger.info("User $userId has already blocked $otherUserId")
            return true // 已经拉黑，视为成功
        }

        // 插入拉黑记录
        val insertSql = """
            INSERT INTO blacklist (user_id, blocked_user_id, created_at, updated_at)
            VALUES (?, ?, ?, ?)
        """.trimIndent()

        val rowsAffected = jdbcTemplate.update(insertSql, userId, otherUserId, now, now)

        if (rowsAffected > 0) {
            // 如果存在聊天状态记录，也将其更新为BLOCKED状态
            val updateChatStatusSql = """
                UPDATE chat_status
                SET status = ?, updated_at = ?
                WHERE (user_id = ? AND other_user_id = ?) OR (user_id = ? AND other_user_id = ?)
            """.trimIndent()

            val chatStatusRows = jdbcTemplate.update(updateChatStatusSql,
                ChatStatusType.BLOCKED.name, now,
                userId, otherUserId, otherUserId, userId)

            // 直接处理聊天状态更新事件，避免Spring依赖注入问题
            val event = ChatStatusUpdateEvent(userId, otherUserId, ChatStatusType.BLOCKED.name)
            handleChatStatusUpdate(event)
            logger.info("Handled chat status update event: $userId blocked $otherUserId, chat status updated: $chatStatusRows")
        }

        logger.info("Blocked user $otherUserId by $userId, rows affected: $rowsAffected")
        logger.info("Block operation details: userId=$userId, blockedUserId=$otherUserId")
        return rowsAffected > 0
    }

    /**
     * 更新聊天状态（用于取消拉黑时恢复聊天状态）
     */
    fun updateChatStatus(userId: Long, otherUserId: Long, status: String): Boolean {
        val now = LocalDateTime.now()

        // 验证状态值是否有效
        val validStatuses = listOf("PENDING", "CONFIRMED", "REJECTED", "BLOCKED", "MUTUAL")
        if (status !in validStatuses) {
            logger.warn("Invalid chat status: $status")
            return false
        }

        val updateSql = """
            UPDATE chat_status
            SET status = ?, updated_at = ?
            WHERE (user_id = ? AND other_user_id = ?) OR (user_id = ? AND other_user_id = ?)
        """.trimIndent()

        val rowsAffected = jdbcTemplate.update(updateSql,
            status, now,
            userId, otherUserId, otherUserId, userId)

        if (rowsAffected > 0) {
            val event = ChatStatusUpdateEvent(userId, otherUserId, status)
            handleChatStatusUpdate(event)
            logger.info("Handled chat status update event: $userId <-> $otherUserId, status: $status")
        }

        logger.info("Updated chat status between $userId and $otherUserId to $status, rows affected: $rowsAffected")
        return rowsAffected > 0
    }

    /**
     * 检查两个用户是否互关
     */
    fun isMutualFollow(userId: Long, otherUserId: Long): Boolean {
        val sql = """
            SELECT COUNT(*) FROM follows
            WHERE (user_id = ? AND follow_user_id = ?) OR (user_id = ? AND follow_user_id = ?)
        """.trimIndent()

        val followCount = jdbcTemplate.queryForObject(sql, Int::class.java, userId, otherUserId, otherUserId, userId) ?: 0
        return followCount == 2 // 互关意味着数据库中有两条记录
    }

    /**
     * 检查用户是否被拉黑
     */
    fun isUserBlocked(blockerId: Long, blockedUserId: Long): Boolean {
        val sql = """
            SELECT COUNT(*) FROM blacklist
            WHERE user_id = ? AND blocked_user_id = ?
        """.trimIndent()

        val blockCount = jdbcTemplate.queryForObject(sql, Int::class.java, blockerId, blockedUserId) ?: 0
        return blockCount > 0
    }

    /**
     * 增加聊天状态计数
     */
    private fun incrementChatStatusCount(userId: Long, otherUserId: Long) {
        val now = LocalDateTime.now()

        // 检查是否已存在聊天状态记录
        val existingSql = """
            SELECT id, message_count FROM chat_status
            WHERE (user_id = ? AND other_user_id = ?) OR (user_id = ? AND other_user_id = ?)
        """.trimIndent()

        val existingRecord = jdbcTemplate.query(existingSql, { rs, _ ->
            mapOf("id" to rs.getLong("id"), "message_count" to rs.getInt("message_count"))
        }, userId, otherUserId, otherUserId, userId).firstOrNull()

        if (existingRecord != null) {
            // 更新现有记录
            val newCount = existingRecord["message_count"] as Int + 1
            val updateSql = """
                UPDATE chat_status
                SET message_count = ?, last_message_time = ?, updated_at = ?
                WHERE id = ?
            """.trimIndent()
            jdbcTemplate.update(updateSql, newCount, now, now, existingRecord["id"])
        } else {
            // 创建新记录
            val insertSql = """
                INSERT INTO chat_status (user_id, other_user_id, status, message_count, last_message_time, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
            jdbcTemplate.update(insertSql, userId, otherUserId, ChatStatusType.CONFIRMED.name, 1, now, now, now)
        }
    }

    /**
     * 手动处理聊天状态更新事件（避免Spring依赖注入问题）
     */
    private fun handleChatStatusUpdate(event: ChatStatusUpdateEvent) {
        logger.info("=== HANDLING CHAT STATUS UPDATE EVENT ===")
        logger.info("Chat status updated: user ${event.userId} -> ${event.otherUserId}, status: ${event.newStatus}")

        try {
            // 直接调用WebSocket广播，不通过Spring事件机制
            broadcastChatStatusUpdate(event.userId, event.otherUserId, event.newStatus)
            logger.info("Successfully notified users about chat status update")
        } catch (e: Exception) {
            logger.error("Failed to handle chat status update event", e)
        }
        logger.info("=== END HANDLING CHAT STATUS UPDATE EVENT ===")
    }

    /**
     * 广播聊天状态更新到WebSocket客户端
     */
    private fun broadcastChatStatusUpdate(userId: Long, otherUserId: Long, newStatus: String) {
        try {
            // 向操作用户推送状态更新通知（操作者视角）
            val payloadForOperator = mapOf(
                "otherUserId" to otherUserId,
                "newStatus" to newStatus,
                "isOperator" to true,  // 标识这是操作者
                "timestamp" to java.time.LocalDateTime.now().toString()
            )
            broadcastToUser(userId, payloadForOperator, "chat_status_update")

            // 向对方用户推送状态更新通知（被操作者视角）
            val payloadForTarget = mapOf(
                "otherUserId" to userId,  // 从对方的视角看，操作者就是otherUserId
                "newStatus" to newStatus,
                "isOperator" to false,  // 标识这不是操作者
                "timestamp" to java.time.LocalDateTime.now().toString()
            )
            broadcastToUser(otherUserId, payloadForTarget, "chat_status_update")
        } catch (e: Exception) {
            logger.error("Failed to broadcast chat status update", e)
        }
    }

    /**
     * 标记消息为已读
     */
    fun markMessagesAsRead(messageIds: List<Long>, readerId: Long): Int {
        if (messageIds.isEmpty()) return 0

        val now = LocalDateTime.now()
        val sql = """
            UPDATE messages
            SET is_read = true, read_at = ?, updated_at = ?
            WHERE id IN (${messageIds.joinToString(",")})
            AND receiver_id = ?
            AND is_read = false
        """.trimIndent()

        return try {
            val rowsAffected = jdbcTemplate.update(sql, now, now, readerId)
            logger.info("Marked $rowsAffected messages as read by user $readerId")
            rowsAffected
        } catch (e: Exception) {
            logger.error("Failed to mark messages as read", e)
            0
        }
    }

    /**
     * 标记 merchant_messages 表中的消息为已读（供商家-用户会话使用）
     */
    fun markMerchantMessagesAsRead(messageIds: List<Long>, readerId: Long): Int {
        if (messageIds.isEmpty()) return 0
        val now = LocalDateTime.now()
        val inClause = messageIds.joinToString(",")
        val sql = """
            UPDATE merchant_messages
            SET is_read = true, read_at = ?, updated_at = ?
            WHERE id IN ($inClause) AND (merchant_user_id = ? OR user_id = ?) AND is_read = false
        """.trimIndent()

        return try {
            val rowsAffected = jdbcTemplate.update(sql, now, now, readerId, readerId)
            logger.info("Marked $rowsAffected merchant_messages as read by reader $readerId")

            // Recompute and sync merchant_chat_sessions unread counts for affected pairs
            try {
                val pairSql = "SELECT DISTINCT user_id, merchant_user_id FROM merchant_messages WHERE id IN ($inClause)"
                val pairs: List<Pair<Long, Long>> = jdbcTemplate.query(pairSql, { rs, _ ->
                    Pair(rs.getLong("user_id"), rs.getLong("merchant_user_id"))
                })

                pairs.forEach { pair ->
                    val uId = pair.first
                    val mId = pair.second

                    val unreadUserSql = "SELECT COUNT(*) FROM merchant_messages WHERE user_id = ? AND merchant_user_id = ? AND sender_is_merchant = 0 AND is_read = false"
                    val unreadMerchantSql = "SELECT COUNT(*) FROM merchant_messages WHERE user_id = ? AND merchant_user_id = ? AND sender_is_merchant = 1 AND is_read = false"

                    val unreadUser = try { jdbcTemplate.queryForObject(unreadUserSql, Int::class.java, uId, mId) ?: 0 } catch (_: Exception) { 0 }
                    val unreadMerchant = try { jdbcTemplate.queryForObject(unreadMerchantSql, Int::class.java, uId, mId) ?: 0 } catch (_: Exception) { 0 }

                    val updateSessionSql = "UPDATE merchant_chat_sessions SET unread_count_user = ?, unread_count_merchant = ?, updated_at = ? WHERE user_id = ? AND merchant_user_id = ?"
                    try {
                        jdbcTemplate.update(updateSessionSql, unreadUser, unreadMerchant, LocalDateTime.now(), uId, mId)
                    } catch (e: Exception) {
                        logger.warn("Failed to update merchant_chat_sessions for pair user=$uId merchant=$mId: ${e.message}")
                    }

                    // Broadcast an update so web clients can refresh badges in real-time
                    val payload = mapOf("userId" to uId, "merchantUserId" to mId, "unreadCountUser" to unreadUser, "unreadCountMerchant" to unreadMerchant)
                    try { broadcastToUser(mId, payload, "merchant_unread_update") } catch (_: Exception) {}
                    try { broadcastToUser(uId, payload, "merchant_unread_update") } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                logger.warn("Failed to recompute merchant_chat_sessions unread counts: ${e.message}")
            }

            rowsAffected
        } catch (e: Exception) {
            logger.error("Failed to mark merchant_messages as read", e)
            0
        }
    }

    /**
     * 广播消息到指定用户的增强版本，支持自定义消息类型
     */
    private fun broadcastToUser(userId: Long, payload: Any, messageType: String) {
        try {
            logger.info("Broadcasting to user $userId, messageType: $messageType")

            // 使用静态的WebSocketSessionManager进行广播
            WebSocketSessionManager.broadcastToUser(userId, payload, messageType)

        } catch (e: Exception) {
            logger.error("Failed to broadcast to user $userId", e)
        }
    }
}

/**
 * 新聊天事件 - 当两个用户之间第一次发送消息时发布
 */
data class NewChatEvent(
    val senderId: Long,
    val receiverId: Long,
    val messageContent: String
)

/**
 * 新消息事件 - 当用户发送消息时发布（用于实时更新消息页面）
 */
data class NewMessageEvent(
    val senderId: Long,
    val receiverId: Long,
    val messageContent: String,
    val merchantUserId: Long? = null,
    val storeId: Long? = null
)

/**
 * 聊天状态更新事件 - 当聊天状态发生变化时发布（确认/拒绝/拉黑）
 */
data class ChatStatusUpdateEvent(
    val userId: Long,           // 操作用户ID
    val otherUserId: Long,      // 对方用户ID
    val newStatus: String,      // 新状态：CONFIRMED, REJECTED, BLOCKED
    val timestamp: java.time.LocalDateTime = java.time.LocalDateTime.now()
)