package com.tiktok.chat.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.chat.dto.MessageDto
import com.tiktok.chat.dto.MessagesResponse
import com.tiktok.chat.dto.SendMessageRequest
import com.tiktok.chat.service.ChatSessionService
import com.tiktok.chat.service.MessageService
import com.tiktok.chat.service.OnlineStatusService
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.*

/**
 * 标记消息已读请求
 */
data class MarkMessagesAsReadRequest(
    val userId: Long,
    val messageIds: List<Long>
)

/**
 * 简单的内存缓存实现，用于减少数据库查询
 */
object SimpleCache {
    private val blockedUsersCache = java.util.concurrent.ConcurrentHashMap<Long, Pair<List<Long>, Long>>()
    private val chattingUsersCache = java.util.concurrent.ConcurrentHashMap<Long, Pair<List<Long>, Long>>()
    private val cacheValidityMs = 30_000L // 缓存30秒

    fun getBlockedUsers(userId: Long): List<Long>? {
        val cached = blockedUsersCache[userId]
        return if (cached != null && System.currentTimeMillis() - cached.second < cacheValidityMs) {
            cached.first
        } else {
            null
        }
    }

    fun setBlockedUsers(userId: Long, blockedUsers: List<Long>) {
        blockedUsersCache[userId] = blockedUsers to System.currentTimeMillis()
    }

    fun getChattingUsers(userId: Long): List<Long>? {
        val cached = chattingUsersCache[userId]
        return if (cached != null && System.currentTimeMillis() - cached.second < cacheValidityMs) {
            cached.first
        } else {
            null
        }
    }

    fun setChattingUsers(userId: Long, chattingUsers: List<Long>) {
        chattingUsersCache[userId] = chattingUsers to System.currentTimeMillis()
    }

    fun invalidateBlockedUsers(userId: Long) {
        blockedUsersCache.remove(userId)
    }

    fun invalidateChattingUsers(userId: Long) {
        chattingUsersCache.remove(userId)
    }
}

/**
 * 聊天相关接口控制器
 */
@RestController
@RequestMapping("/chat")
open class ChatController(
    private val messageService: MessageService,
    private val chatSessionService: ChatSessionService,
    private val onlineStatusService: OnlineStatusService,
    private val jdbcTemplate: JdbcTemplate
) {

    private val logger = LoggerFactory.getLogger(ChatController::class.java)

    /**
     * 发送消息
     */
    @PostMapping("/messages")
    fun sendMessage(@RequestBody request: SendMessageRequest): ApiResponse<MessageDto> {
        logger.info("Send message request: ${request.senderId} -> ${request.receiverId}")

        return try {
            val message = messageService.sendMessage(request)

            // 发送消息后，使发送者和接收者的缓存失效
            SimpleCache.invalidateChattingUsers(request.senderId)
            SimpleCache.invalidateChattingUsers(request.receiverId)

            ApiResponse.success(message)
        } catch (e: Exception) {
            logger.error("Failed to send message", e)
            ApiResponse.error(500, "发送消息失败: ${e.message}")
        }
    }

    /**
     * 获取用户的所有对话线程（用于消息页面）
     */
    @GetMapping("/conversations/{userId}")
    fun getUserConversations(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "15") limit: Int
    ): ApiResponse<List<Map<String, Any>>> {
        logger.debug("Get user conversations for user: $userId, limit: $limit")

        return try {
            // 获取用户的所有对话，按最后消息时间倒序排列
            val conversations = messageService.getUserConversations(userId, limit)
            ApiResponse.success(conversations)
        } catch (e: Exception) {
            logger.error("Failed to get user conversations", e)
            ApiResponse.error(500, "获取对话列表失败: ${e.message}")
        }
    }

    /**
     * 批量获取与多个用户之间的未读消息数量
     */
    @GetMapping("/unread-count/batch")
    fun getUnreadCountBatch(
        @RequestParam userId: Long,
        @RequestParam otherUserIds: List<Long>
    ): ApiResponse<Map<Long, Int>> {
        logger.debug("Get batch unread counts for user $userId with users: $otherUserIds")

        return try {
            val results = mutableMapOf<Long, Int>()
            otherUserIds.forEach { otherUserId ->
                val unreadCount = messageService.getUnreadCountUserMessages(userId, otherUserId)
                results[otherUserId] = unreadCount
            }
            ApiResponse.success(results)
        } catch (e: Exception) {
            logger.error("Failed to get batch unread counts for user $userId", e)
            ApiResponse.error(500, "批量获取未读数量失败: ${e.message}")
        }
    }

    /**
     * 获取两个用户之间的未读消息数量
     */
    @GetMapping("/unread-count/{userId}/{otherUserId}")
    fun getUnreadCountBetweenUsers(
        @PathVariable userId: Long,
        @PathVariable otherUserId: Long
    ): ApiResponse<Int> {
        logger.info("Get unread count between users: $userId and $otherUserId")

        return try {
            val unreadCount = messageService.getUnreadCountUserMessages(userId, otherUserId)
            ApiResponse.success(unreadCount)
        } catch (e: Exception) {
            logger.error("Failed to get unread count between users", e)
            ApiResponse.error(500, "获取未读数量失败: ${e.message}")
        }
    }

    /**
     * 获取商家-用户之间的未读消息数量（merchant -> user）
     */
    @GetMapping("/merchant/unread-count/{userId}/{merchantUserId}")
    fun getMerchantUnreadCount(
        @PathVariable userId: Long,
        @PathVariable merchantUserId: Long
    ): ApiResponse<Int> {
        logger.info("Get merchant unread count: userId=$userId merchantUserId=$merchantUserId")
        return try {
            val unread = messageService.getUnreadCountMerchantMessages(userId, merchantUserId)
            ApiResponse.success(unread)
        } catch (e: Exception) {
            logger.error("Failed to get merchant unread count", e)
            ApiResponse.error(500, "获取商家未读数量失败: ${e.message}")
        }
    }

    /**
     * 标记 merchant_messages 中的消息为已读（仅作用于商家-用户会话）
     */
    @PostMapping("/merchant/messages/read")
    fun markMerchantMessagesRead(@RequestBody request: MarkMessagesAsReadRequest): ApiResponse<Map<String, Any>> {
        logger.info("Mark merchant messages as read: userId=${request.userId}, messageIds=${request.messageIds}")
        return try {
            val updated = messageService.markMerchantMessagesAsRead(request.messageIds, request.userId)
            ApiResponse.success(mapOf("updatedMerchantMessages" to updated))
        } catch (e: Exception) {
            logger.error("Failed to mark merchant messages as read", e)
            ApiResponse.error(500, "标记商家消息已读失败: ${e.message}")
        }
    }

    /**
     * 确认聊天请求
     */
    @PostMapping("/chat/confirm/{userId}/{otherUserId}")
    fun confirmChat(
        @PathVariable userId: Long,
        @PathVariable otherUserId: Long
    ): ApiResponse<String> {
        logger.info("Confirm chat request: $userId confirms chat with $otherUserId")

        return try {
            val result = messageService.confirmChat(userId, otherUserId)
            if (result) {
                ApiResponse.success("聊天已确认")
            } else {
                ApiResponse.error(500, "确认聊天失败")
            }
        } catch (e: Exception) {
            logger.error("Failed to confirm chat", e)
            ApiResponse.error(500, "确认聊天失败: ${e.message}")
        }
    }

    /**
     * 拒绝聊天请求
     */
    @PostMapping("/chat/reject/{userId}/{otherUserId}")
    fun rejectChat(
        @PathVariable userId: Long,
        @PathVariable otherUserId: Long
    ): ApiResponse<String> {
        logger.info("Reject chat request: $userId rejects chat with $otherUserId")

        return try {
            val result = messageService.rejectChat(userId, otherUserId)
            if (result) {
                ApiResponse.success("聊天已拒绝")
            } else {
                ApiResponse.error(500, "拒绝聊天失败")
            }
        } catch (e: Exception) {
            logger.error("Failed to reject chat", e)
            ApiResponse.error(500, "拒绝聊天失败: ${e.message}")
        }
    }

    /**
     * 拉黑用户
     */
    @PostMapping("/chat/block/{userId}/{otherUserId}")
    fun blockUser(
        @PathVariable userId: Long,
        @PathVariable otherUserId: Long
    ): ApiResponse<String> {
        logger.info("Block user request: $userId blocks $otherUserId")

        return try {
            val result = messageService.blockUser(userId, otherUserId)
            if (result) {
                // 拉黑操作后使缓存失效
                SimpleCache.invalidateBlockedUsers(userId)
                ApiResponse.success("用户已拉黑")
            } else {
                ApiResponse.error(500, "拉黑用户失败")
            }
        } catch (e: Exception) {
            logger.error("Failed to block user", e)
            ApiResponse.error(500, "拉黑用户失败: ${e.message}")
        }
    }

    /**
     * 更新聊天状态（用于取消拉黑时恢复聊天状态）
     */
    @PutMapping("/chat/status/{userId}/{otherUserId}")
    fun updateChatStatus(
        @PathVariable userId: Long,
        @PathVariable otherUserId: Long,
        @RequestParam status: String
    ): ApiResponse<String> {
        logger.info("Update chat status request: $userId <-> $otherUserId, status: $status")

        return try {
            val result = messageService.updateChatStatus(userId, otherUserId, status)
            if (result) {
                ApiResponse.success("聊天状态已更新")
            } else {
                ApiResponse.error(500, "更新聊天状态失败")
            }
        } catch (e: Exception) {
            logger.error("Failed to update chat status", e)
            ApiResponse.error(500, "更新聊天状态失败: ${e.message}")
        }
    }

    /**
     * 标记消息已读
     */
    @PostMapping("/messages/read")
    fun markMessagesAsRead(@RequestBody request: MarkMessagesAsReadRequest): ApiResponse<Map<String, Any>> {
        logger.info("Mark messages as read: userId=${request.userId}, messageIds=${request.messageIds}")

        return try {
            // Update normal messages table
            val updatedCountMessages = messageService.markMessagesAsRead(request.messageIds, request.userId)
            // Also attempt to update merchant_messages table (merchant-user conversations)
            val updatedCountMerchant = messageService.markMerchantMessagesAsRead(request.messageIds, request.userId)
            val totalUpdated = updatedCountMessages + updatedCountMerchant
            ApiResponse.success(mapOf(
                "updatedCount" to totalUpdated,
                "updatedMessages" to updatedCountMessages,
                "updatedMerchantMessages" to updatedCountMerchant,
                "message" to "消息已标记为已读"
            ))
        } catch (e: Exception) {
            logger.error("Failed to mark messages as read", e)
            ApiResponse.error(500, "标记消息已读失败: ${e.message}")
        }
    }

    /**
     * 获取对话历史
     */
    @GetMapping("/conversations/{userId1}/{userId2}")
    fun getConversation(
        @PathVariable userId1: Long,
        @PathVariable userId2: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int
    ): ApiResponse<MessagesResponse> {
        logger.info("Get conversation between $userId1 and $userId2, page: $page, size: $size")

        return try {
            val conversation = messageService.getConversation(userId1, userId2, page, size)
            ApiResponse.success(conversation)
        } catch (e: Exception) {
            logger.error("Failed to get conversation", e)
            ApiResponse.error(500, "获取对话失败: ${e.message}")
        }
    }

    /**
     * 获取商家-用户会话的消息（供移动端使用）
     * 注意：返回字段为 camelCase，与移动端约定一致
     */
    @GetMapping("/merchant/messages")
    fun getMerchantMessages(
        @RequestParam userId: Long,
        @RequestParam merchantUserId: Long,
        @RequestParam(value = "limit", defaultValue = "50") limit: Int,
        @RequestParam(value = "offset", defaultValue = "0") offset: Int
    ): ApiResponse<List<Map<String, Any>>> {
        return try {
            val sql = """
                SELECT id, user_id AS userId, merchant_user_id AS merchantUserId, sender_is_merchant AS senderIsMerchant,
                       content, message_type AS messageType, client_message_id AS clientMessageId, image_url AS imageUrl,
                       is_read AS isRead, read_at AS readAt, created_at AS createdAt, updated_at AS updatedAt
                FROM merchant_messages
                WHERE user_id = ? AND merchant_user_id = ?
                ORDER BY created_at DESC
                LIMIT ? OFFSET ?
            """.trimIndent()

            val rawMessages = jdbcTemplate.query(sql, { rs, _ ->
                mapOf(
                    "id" to rs.getLong("id"),
                    "userId" to rs.getLong("userId"),
                    "merchantUserId" to rs.getLong("merchantUserId"),
                    "senderIsMerchant" to rs.getInt("senderIsMerchant"),
                    "content" to rs.getString("content"),
                    "messageType" to rs.getInt("messageType"),
                    "clientMessageId" to rs.getString("clientMessageId"),
                    "imageUrl" to rs.getString("imageUrl"),
                    "isRead" to rs.getBoolean("isRead"),
                    "readAt" to rs.getTimestamp("readAt")?.toInstant()?.toString(),
                    "createdAt" to rs.getTimestamp("createdAt")?.toInstant()?.toString(),
                    "updatedAt" to rs.getTimestamp("updatedAt")?.toInstant()?.toString()
                )
            }, userId, merchantUserId, limit, offset)

            val messages: List<Map<String, Any>> = rawMessages.map { row ->
                row.entries.associate { (k, v) ->
                    val value: Any = when (k) {
                        "readAt", "createdAt", "updatedAt" -> (v as? java.time.LocalDateTime)?.let { it.toString() } ?: (v ?: "")
                        else -> (v ?: "")
                    }
                    k to value
                }
            }

            ApiResponse.success(messages)
        } catch (e: Exception) {
            logger.error("Failed to get merchant messages", e)
            ApiResponse.error(500, "获取商家消息失败: ${e.message}")
        }
    }

    /**
     * 接收来自商家后端的商家消息并持久化（供 merchant-backend 转发）
     */
    @PostMapping("/merchant/messages")
    fun postMerchantMessage(@RequestBody body: Map<String, Any>): ApiResponse<MessageDto> {
        return try {
            val userId = (body["userId"] as Number).toLong()
            val merchantUserId = (body["merchantUserId"] as Number).toLong()
            val senderIsMerchant = when (val v = body["senderIsMerchant"]) {
                is Boolean -> v
                is Number -> v.toInt() == 1
                else -> true
            }
            val actualSenderId = (body["actualSenderId"] as? Number)?.toLong() ?: merchantUserId
            val content = body["content"] as? String ?: ""
            val messageType = (body["messageType"] as? Number)?.toInt() ?: 1
            val clientMessageId = body["clientMessageId"] as? String

            val message = messageService.sendMerchantMessage(userId, merchantUserId, senderIsMerchant, actualSenderId, content, messageType, clientMessageId)
            ApiResponse.success(message)
        } catch (e: Exception) {
            logger.error("Failed to forward merchant message", e)
            ApiResponse.error(500, "转发商家消息失败: ${e.message}")
        }
    }

    /**
     * 根据 storeId 查询店铺所属商家用户 user_id（用于移动端或其它服务进行路由）
     */
    @GetMapping("/store/{storeId}/owner")
    fun getStoreOwner(@PathVariable storeId: Long): ApiResponse<Map<String, Any>> {
        return try {
            val sql = "SELECT user_id FROM stores WHERE id = ?"
            val ownerUserId = try {
                jdbcTemplate.queryForObject(sql, Long::class.java, storeId)
            } catch (_: Exception) {
                null
            }
            if (ownerUserId == null) {
                ApiResponse.error(404, "store_not_found")
            } else {
                ApiResponse.success(mapOf("storeId" to storeId, "ownerUserId" to ownerUserId))
            }
        } catch (e: Exception) {
            logger.error("Failed to get store owner for storeId=$storeId", e)
            ApiResponse.error(500, "获取店铺所属商家失败: ${e.message}")
        }
    }

    /**
     * 获取店铺详情（名称与 logo），用于在聊天页显示店铺名称与logo
     */
    @GetMapping("/store/{storeId}")
    fun getStoreDetails(@PathVariable storeId: Long): ApiResponse<Map<String, Any>> {
        return try {
            // Include contact phone/email so mobile client can display contact info directly
            val sql = "SELECT id, name, logo_url, contact_phone, contact_email FROM stores WHERE id = ?"
            val map = try {
                jdbcTemplate.queryForMap(sql, storeId)
            } catch (_: Exception) {
                null
            }
            if (map == null) {
                ApiResponse.error(404, "store_not_found")
            } else {
                val res = mapOf(
                    "id" to (map["id"] as Number).toLong(),
                    "name" to (map["name"] as? String ?: ""),
                    "logoUrl" to (map["logo_url"] as? String ?: ""),
                    "contactPhone" to (map["contact_phone"] as? String ?: ""),
                    "contactEmail" to (map["contact_email"] as? String ?: "")
                )
                ApiResponse.success(res)
            }
        } catch (e: Exception) {
            logger.error("Failed to get store details for storeId=$storeId", e)
            ApiResponse.error(500, "获取店铺详情失败: ${e.message}")
        }
    }

    // 暂时移除其他功能，专注于核心消息发送和获取

    /**
     * 测试MessageRepository注入
     */
    @GetMapping("/test-repo")
    fun testRepository(): ApiResponse<String> {
        return try {
            // 直接测试Spring Bean是否创建成功
            logger.info("ChatController created successfully")
            logger.info("MessageService instance: $messageService")
            if (messageService == null) {
                return ApiResponse.error(500, "MessageService is null")
            }

            // 测试MessageRepository是否注入成功
            try {
                val field = messageService.javaClass.getDeclaredField("messageRepository")
                field.isAccessible = true
                val messageRepository = field.get(messageService)
                logger.info("MessageRepository instance: $messageRepository")

                if (messageRepository == null) {
                    return ApiResponse.error(500, "MessageRepository is null in MessageService")
                }

                // MessageRepository实例存在，说明注入成功
                return ApiResponse.success("MessageRepository is injected successfully")
            } catch (e: Exception) {
                logger.error("Failed to access MessageRepository", e)
                return ApiResponse.error(500, "Failed to access MessageRepository: ${e.message}")
            }
        } catch (e: Exception) {
            logger.error("Failed to check repository", e)
            ApiResponse.error(500, "Failed to check repository: ${e.message}")
        }
    }

    /**
     * 获取用户的聊天会话列表
     */
    @GetMapping("/sessions/{userId}")
    fun getUserSessions(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int
    ): ApiResponse<Any> {
        logger.info("Get chat sessions for user $userId, page: $page, size: $size")

        return try {
            val sessions = chatSessionService.getUserSessions(userId, page, size)
            ApiResponse.success(sessions)
        } catch (e: Exception) {
            logger.error("Failed to get user sessions", e)
            ApiResponse.error("获取会话列表失败: ${e.message}")
        }
    }

    /**
     * 获取与用户存在聊天记录的所有用户ID（直接查询messages表）
     */
    @GetMapping("/chatting-users/{userId}")
    fun getChattingUserIds(@PathVariable userId: Long): ApiResponse<Any> {
        logger.debug("Get chatting user IDs for user $userId")

        return try {
            // 尝试从缓存获取
            val cachedChattingUsers = SimpleCache.getChattingUsers(userId)
            if (cachedChattingUsers != null) {
                return ApiResponse.success(cachedChattingUsers)
            }

            val userIds = messageService.getChattingUserIds(userId)

            // 存入缓存
            SimpleCache.setChattingUsers(userId, userIds)

            ApiResponse.success(userIds)
        } catch (e: Exception) {
            logger.error("Failed to get chatting user IDs", e)
            ApiResponse.error("获取聊天用户列表失败: ${e.message}")
        }
    }

    /**
     * 获取在线状态
     */
    @GetMapping("/online-status/{userId}")
    fun getOnlineStatus(@PathVariable userId: Long): ApiResponse<Any> {
        return try {
            val status = onlineStatusService.getUserStatus(userId)
            ApiResponse.success(status?.let {
                mapOf(
                    "userId" to it.userId,
                    "status" to it.status.name.lowercase(),
                    "lastSeen" to it.lastSeen,
                    "description" to it.getTimeAgoDescription()
                )
            })
        } catch (e: Exception) {
            logger.error("Failed to get online status", e)
            ApiResponse.error("获取在线状态失败: ${e.message}")
        }
    }

    /**
     * 获取在线用户统计
     */
    @GetMapping("/online-stats")
    fun getOnlineStats(): ApiResponse<Map<String, Any>> {
        return try {
            val stats = onlineStatusService.getOnlineStats()
            ApiResponse.success(stats)
        } catch (e: Exception) {
            logger.error("Failed to get online stats", e)
            ApiResponse.error(500, "获取在线统计失败: ${e.message}")
        }
    }

    /**
     * 获取用户拉黑的用户ID列表
     */
    @GetMapping("/blocked-users/{userId}")
    fun getBlockedUserIds(@PathVariable userId: Long): ApiResponse<List<Long>> {
        return try {
            // 尝试从缓存获取
            val cachedBlockedUsers = SimpleCache.getBlockedUsers(userId)
            if (cachedBlockedUsers != null) {
                return ApiResponse.success(cachedBlockedUsers)
            }

            // 从blacklist表中获取当前用户拉黑的所有用户ID
            val sql = "SELECT blocked_user_id FROM blacklist WHERE user_id = ?"
            val blockedUserIds = jdbcTemplate.query(sql, { rs, _ -> rs.getLong("blocked_user_id") }, userId)

            // 存入缓存
            SimpleCache.setBlockedUsers(userId, blockedUserIds)

            logger.debug("Found blocked user IDs for user $userId: ${blockedUserIds.size} users")
            ApiResponse.success(blockedUserIds)
        } catch (e: Exception) {
            logger.error("Failed to get blocked user IDs for user $userId", e)
            ApiResponse.error(500, "获取拉黑用户列表失败: ${e.message}")
        }
    }

    /**
     * 获取聊天状态
     */
    @GetMapping("/status")
    fun getChatStatus(
        @RequestParam userId: Long,
        @RequestParam otherUserId: Long
    ): ApiResponse<Map<String, Any>> {
        return try {
            val chatStatus = messageService.getChatStatus(userId, otherUserId)
            val messageCount = chatStatus?.messageCount ?: 0

            val response = mapOf(
                "userId" to userId,
                "otherUserId" to otherUserId,
                "status" to (chatStatus?.status?.name ?: "NONE"),
                "messageCount" to messageCount,
                "lastMessageTime" to (chatStatus?.lastMessageTime?.toString() ?: "")
            )
            ApiResponse.success(response)
        } catch (e: Exception) {
            logger.error("Failed to get chat status between $userId and $otherUserId", e)
            ApiResponse.error(500, "获取聊天状态失败: ${e.message}")
        }
    }

    /**
     * 批量获取聊天状态（包含业务逻辑判断）
     */
    @GetMapping("/status/batch")
    fun getChatStatusesBatch(
        @RequestParam userId: Long,
        @RequestParam otherUserIds: List<Long>
    ): ApiResponse<Map<Long, Map<String, Any>>> {
        return try {
            val results = mutableMapOf<Long, Map<String, Any>>()
            otherUserIds.forEach { otherUserId ->
                // 检查是否互关
                val isMutualFollow = messageService.isMutualFollow(userId, otherUserId)

                if (isMutualFollow) {
                    // 互关关系，直接可以聊天
                    results[otherUserId] = mapOf(
                        "status" to "CONFIRMED",
                        "messageCount" to 0,
                        "showButtons" to false,
                        "isMutualFollow" to true
                    )
                } else {
                    // 非互关，检查聊天状态和消息记录
                val chatStatus = messageService.getChatStatus(userId, otherUserId)
                val messageCount = chatStatus?.messageCount ?: 0
                    var showButtons = false
                    var statusName: String

                    // 如果有聊天状态记录，检查具体状态
                    if (chatStatus != null) {
                        statusName = chatStatus.status?.name ?: "INITIAL"

                        // 如果是PENDING状态，需要根据消息发送者来判断
                if (statusName == "PENDING") {
                    // 获取最后一条消息的发送者
                    val lastMessage = messageService.getLastMessageBetweenUsers(userId, otherUserId)
                    if (lastMessage != null) {
                        val senderId = lastMessage.senderId
                        if (userId == senderId) {
                                    // 当前用户是发送者 - 等待对方确认，不能显示按钮
                            statusName = "WAITING"
                                    showButtons = false
                        } else {
                                    // 当前用户是接收者 - 显示确认/拒绝/拉黑按钮
                            statusName = "PENDING"
                                    showButtons = true
                                }
                            } else {
                                // 如果没有消息记录但状态是PENDING，可能是数据不一致，设为初始状态
                                statusName = "INITIAL"
                                showButtons = false
                            }
                        }
                    } else {
                        // 如果没有聊天状态记录（还没聊过天），使用初始状态
                        statusName = "INITIAL"
                        showButtons = false
                }

                // 检查是否是拒绝操作的发起者（针对REJECTED状态）
                var isRejectInitiator = false

                if (statusName == "REJECTED") {
                    // 通过最后一条消息判断谁是拒绝者：消息接收者是拒绝者
                    val lastMessage = messageService.getLastMessageBetweenUsers(userId, otherUserId)
                    if (lastMessage != null) {
                        // 如果当前用户是消息的接收者，那么当前用户是拒绝者
                        if (lastMessage.receiverId == userId) {
                            isRejectInitiator = true
                        }
                        // 如果当前用户是消息的发送者，那么当前用户是被拒绝者，isRejectInitiator=false
                    }
                    logger.info("REJECTED status check: userId=$userId, otherUserId=$otherUserId, lastMessage.senderId=${lastMessage?.senderId}, lastMessage.receiverId=${lastMessage?.receiverId}, isRejectInitiator=$isRejectInitiator")
                }

                // 检查是否是拉黑操作的发起者（针对BLOCKED状态）
                var isBlockInitiator = false

                if (statusName == "BLOCKED") {
                    // 检查blacklist表中当前用户是否拉黑了对方
                    if (messageService.isUserBlocked(userId, otherUserId)) {
                        isBlockInitiator = true
                    }
                    logger.info("BLOCKED status check: userId=$userId, otherUserId=$otherUserId, isBlockInitiator=$isBlockInitiator")
                }

                results[otherUserId] = mapOf(
                    "status" to statusName,
                        "messageCount" to messageCount,
                        "showButtons" to showButtons,
                        "isMutualFollow" to false,
                        "isRejectInitiator" to isRejectInitiator,
                        "isBlockInitiator" to isBlockInitiator
                )
                }
            }
            ApiResponse.success(results)
        } catch (e: Exception) {
            logger.error("Failed to get batch chat statuses for user $userId", e)
            ApiResponse.error(500, "批量获取聊天状态失败: ${e.message}")
        }
    }

    /**
     * 发送消息（用于分享视频等场景，通过Feign调用）
     * 接收视频分享消息并保存到数据库，同时更新聊天会话
     */
    @PostMapping("/chat/messages/send")
    fun sendMessage(@RequestBody request: Map<String, Any>): ApiResponse<Map<String, Any>> {
        return try {
            val senderId = (request["senderId"] as Number).toLong()
            val receiverId = (request["receiverId"] as Number).toLong()
            val content = request["content"] as? String ?: ""
            val messageType = (request["messageType"] as? Number)?.toInt() ?: 1
            val videoId = (request["videoId"] as? Number)?.toLong()

            logger.info("Send message via Feign: senderId=$senderId, receiverId=$receiverId, messageType=$messageType, videoId=$videoId")

            // 创建SendMessageRequest对象
            val sendRequest = SendMessageRequest(
                senderId = senderId,
                receiverId = receiverId,
                content = content,
                messageType = messageType,
                videoId = videoId
            )

            // 调用messageService发送消息
            val message = messageService.sendMessage(sendRequest)

            // 返回成功响应
            ApiResponse.success(mapOf(
                "messageId" to message.id,
                "senderId" to message.senderId,
                "receiverId" to message.receiverId,
                "content" to message.content,
                "messageType" to message.messageType,
                "videoId" to (message.videoId ?: 0L),
                "createdAt" to message.createdAt.toString()
            ))
        } catch (e: Exception) {
            logger.error("Failed to send message via Feign", e)
            ApiResponse.error(500, "发送消息失败: ${e.message}")
        }
    }
}