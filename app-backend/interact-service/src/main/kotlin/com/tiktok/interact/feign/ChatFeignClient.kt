package com.tiktok.interact.feign

import com.tiktok.common.model.ApiResponse
import org.springframework.cache.annotation.CacheEvict
import org.springframework.cache.annotation.Cacheable
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.slf4j.LoggerFactory

/**
 * 用户关系变化通知请求
 */
data class UserRelationChangedRequest(
    val targetUserId: Long,
    val relationType: String, // "follow", "unfollow", "mutual"
    val affectedUserId: Long
)

/**
 * 新聊天可用通知请求
 */
data class NewChatAvailableRequest(
    val targetUserId: Long,
    val senderId: Long,
    val messageContent: String
)

/**
 * 聊天请求通知请求
 */
data class ChatRequestReceivedRequest(
    val targetUserId: Long,
    val requesterId: Long
)

/**
 * 消息页面更新通知请求
 */
data class MessagePageUpdateRequest(
    val targetUserId: Long,
    val updateType: String = "general"
)

/**
 * 与 chat-service 的 Feign 客户端（内部调用）
 */
@FeignClient(name = "chat-service")
interface ChatFeignClient {

    @GetMapping("/chat/sessions/{userId}")
    fun getUserSessions(@PathVariable("userId") userId: Long): ApiResponse<Map<String, Any>>

    @GetMapping("/chat/chatting-users/{userId}")
    fun getChattingUserIds(@PathVariable("userId") userId: Long): ApiResponse<Any>

    @GetMapping("/chat/conversations/{userId}")
    fun getUserConversations(@PathVariable("userId") userId: Long, @RequestParam limit: Int = 15): ApiResponse<List<Map<String, Any>>>

    @GetMapping("/chat/unread-count/{userId}/{otherUserId}")
    fun getUnreadCountBetweenUsers(@PathVariable("userId") userId: Long, @PathVariable("otherUserId") otherUserId: Long): ApiResponse<Int>

    @GetMapping("/chat/unread-count/batch")
    fun getUnreadCountBatch(@RequestParam("userId") userId: Long, @RequestParam("otherUserIds") otherUserIds: List<Long>): ApiResponse<Map<Long, Int>>

    @GetMapping("/chat/status/batch")
    fun getChatStatusesBatch(@RequestParam("userId") userId: Long, @RequestParam("otherUserIds") otherUserIds: List<Long>): ApiResponse<Map<Long, Map<String, Any>>>

    @PostMapping("/chat/confirm/{userId}/{otherUserId}")
    fun confirmChat(@PathVariable("userId") userId: Long, @PathVariable("otherUserId") otherUserId: Long): ApiResponse<String>

    @PostMapping("/chat/reject/{userId}/{otherUserId}")
    fun rejectChat(@PathVariable("userId") userId: Long, @PathVariable("otherUserId") otherUserId: Long): ApiResponse<String>

    @GetMapping("/chat/blocked-users/{userId}")
    fun getBlockedUserIds(@PathVariable("userId") userId: Long): ApiResponse<List<Long>>

    /**
     * 获取单个聊天状态
     */
    @GetMapping("/chat/status")
    fun getChatStatus(
        @RequestParam("userId") userId: Long,
        @RequestParam("otherUserId") otherUserId: Long
    ): ApiResponse<Map<String, Any>>

    @PostMapping("/chat/websocket/notify/user-relation-changed")
    fun notifyUserRelationChanged(@RequestBody request: UserRelationChangedRequest): ApiResponse<Any>

    @PostMapping("/chat/websocket/notify/new-chat-available")
    fun notifyNewChatAvailable(@RequestBody request: NewChatAvailableRequest): ApiResponse<Any>

    @PostMapping("/chat/websocket/notify/chat-request-received")
    fun notifyChatRequestReceived(@RequestBody request: ChatRequestReceivedRequest): ApiResponse<Any>

    @PostMapping("/chat/websocket/notify/message-page-update")
    fun notifyMessagePageUpdate(@RequestBody request: MessagePageUpdateRequest): ApiResponse<Any>

    /**
     * 更新聊天状态（用于互关时更新聊天状态为MUTUAL）
     */
    @PutMapping("/chat/chat/status/{userId}/{otherUserId}")
    fun updateChatStatus(
        @PathVariable("userId") userId: Long,
        @PathVariable("otherUserId") otherUserId: Long,
        @RequestParam("status") status: String
    ): ApiResponse<String>

    /**
     * 发送消息（用于分享视频等场景）
     */
    @PostMapping("/chat/messages/send")
    fun sendMessage(@RequestBody request: Map<String, Any>): ApiResponse<Map<String, Any>>
}

/**
 * 聊天服务包装类，添加缓存功能
 * 在调用失败时自动清除缓存，避免返回过期的错误结果
 */
@Service
open class ChatServiceWrapper(
    private val chatFeignClient: ChatFeignClient
) {
    private val logger = LoggerFactory.getLogger(ChatServiceWrapper::class.java)

    /**
     * 获取与用户存在聊天记录的所有用户ID
     * 注意：不使用缓存，因为聊天用户列表需要实时更新
     */
    open fun getChattingUserIds(userId: Long): List<Long> {
        logger.debug("Fetching chatting user IDs for user $userId")
        return try {
            val chatResp = chatFeignClient.getChattingUserIds(userId)
            logger.debug("Chat service response: $chatResp")
            @Suppress("UNCHECKED_CAST")
            val result = chatResp?.data as? List<Long> ?: emptyList()
            logger.debug("Parsed chatting user IDs: $result")
            result
        } catch (e: Exception) {
            logger.warn("Failed to fetch chatting user IDs for user $userId, clearing cache", e)
            // 调用失败时清除缓存
            evictChattingUsersCache(userId)
            throw e
        }
    }

    /**
     * 清除指定用户的聊天用户缓存
     * 由于不再使用缓存，此方法保留以备将来使用
     */
    open fun evictChattingUsersCache(userId: Long) {
        logger.debug("Chatting users cache eviction requested for user $userId (no-op since cache is disabled)")
    }

    /**
     * 通知用户关系变化
     */
    open fun notifyUserRelationChanged(targetUserId: Long, relationType: String, affectedUserId: Long) {
        try {
            val request = UserRelationChangedRequest(targetUserId, relationType, affectedUserId)
            chatFeignClient.notifyUserRelationChanged(request)
            logger.debug("Notified user $targetUserId about relation change: $relationType with user $affectedUserId")
        } catch (e: Exception) {
            logger.error("Failed to notify user relation change", e)
        }
    }

    /**
     * 通知新聊天可用
     */
    open fun notifyNewChatAvailable(targetUserId: Long, senderId: Long, messageContent: String) {
        try {
            val request = NewChatAvailableRequest(targetUserId, senderId, messageContent)
            chatFeignClient.notifyNewChatAvailable(request)
            logger.debug("Notified user $targetUserId about new chat from user $senderId")
        } catch (e: Exception) {
            logger.error("Failed to notify new chat available", e)
        }
    }

    /**
     * 通知聊天请求
     */
    open fun notifyChatRequestReceived(targetUserId: Long, requesterId: Long) {
        try {
            val request = ChatRequestReceivedRequest(targetUserId, requesterId)
            chatFeignClient.notifyChatRequestReceived(request)
            logger.debug("Notified user $targetUserId about chat request from user $requesterId")
        } catch (e: Exception) {
            logger.error("Failed to notify chat request received", e)
        }
    }

    /**
     * 获取用户的对话列表
     */
    open fun getUserConversations(userId: Long, limit: Int = 15): List<Map<String, Any>> {
        logger.debug("Fetching user conversations for user $userId, limit: $limit")
        return try {
            val response = chatFeignClient.getUserConversations(userId, limit)
            response?.data ?: emptyList()
        } catch (e: Exception) {
            logger.warn("Failed to fetch user conversations for user $userId", e)
            emptyList()
        }
    }

    /**
     * 获取两个用户之间的未读消息数量
     */
    open fun getUnreadCountBetweenUsers(userId: Long, otherUserId: Long): Int {
        logger.debug("Fetching unread count between users $userId and $otherUserId")
        return try {
            val response = chatFeignClient.getUnreadCountBetweenUsers(userId, otherUserId)
            response?.data ?: 0
        } catch (e: Exception) {
            logger.warn("Failed to fetch unread count between users $userId and $otherUserId", e)
            0
        }
    }

    /**
     * 批量获取与多个用户之间的未读消息数量
     */
    open fun getUnreadCountBatch(userId: Long, otherUserIds: List<Long>): Map<Long, Int> {
        logger.debug("Fetching batch unread counts for user $userId with users: $otherUserIds")
        return try {
            val response = chatFeignClient.getUnreadCountBatch(userId, otherUserIds)
            response?.data ?: emptyMap()
        } catch (e: Exception) {
            logger.warn("Failed to fetch batch unread counts for user $userId", e)
            emptyMap()
        }
    }

    /**
     * 通知消息页面更新
     */
    open fun notifyMessagePageUpdate(targetUserId: Long, updateType: String = "general") {
        try {
            val request = MessagePageUpdateRequest(targetUserId, updateType)
            chatFeignClient.notifyMessagePageUpdate(request)
            logger.debug("Notified user $targetUserId about message page update: $updateType")
        } catch (e: Exception) {
            logger.error("Failed to notify message page update", e)
        }
    }

    /**
     * 确认聊天
     */
    open fun confirmChat(userId: Long, otherUserId: Long): Boolean {
        return try {
            val response = chatFeignClient.confirmChat(userId, otherUserId)
            response?.code == 200
        } catch (e: Exception) {
            logger.error("Failed to confirm chat between $userId and $otherUserId", e)
            false
        }
    }

    /**
     * 拒绝聊天
     */
    open fun rejectChat(userId: Long, otherUserId: Long): Boolean {
        return try {
            val response = chatFeignClient.rejectChat(userId, otherUserId)
            response?.code == 200
        } catch (e: Exception) {
            logger.error("Failed to reject chat between $userId and $otherUserId", e)
            false
        }
    }

    /**
     * 批量获取聊天状态
     */
    open fun getChatStatusesBatch(userId: Long, otherUserIds: List<Long>): Map<Long, Map<String, Any>> {
        return try {
            val response = chatFeignClient.getChatStatusesBatch(userId, otherUserIds)
            response?.data ?: emptyMap()
        } catch (e: Exception) {
            logger.error("Failed to get batch chat statuses for user $userId", e)
            emptyMap()
        }
    }

    /**
     * 获取用户拉黑的用户ID列表
     */
    open fun getBlockedUserIds(userId: Long): Set<Long> {
        return try {
            val response = chatFeignClient.getBlockedUserIds(userId)
            response?.data?.toSet() ?: emptySet()
        } catch (e: Exception) {
            logger.error("Failed to get blocked user IDs for user $userId", e)
            emptySet()
        }
    }

    /**
     * 获取单个聊天状态
     */
    open fun getChatStatus(userId: Long, otherUserId: Long): Map<String, Any>? {
        return try {
            val response = chatFeignClient.getChatStatus(userId, otherUserId)
            response?.data
        } catch (e: Exception) {
            logger.error("Failed to get chat status between $userId and $otherUserId", e)
            null
        }
    }

    /**
     * 更新聊天状态（用于互关时更新聊天状态为MUTUAL）
     */
    open fun updateChatStatus(userId: Long, otherUserId: Long, status: String): Boolean {
        return try {
            val response = chatFeignClient.updateChatStatus(userId, otherUserId, status)
            response?.code == 200
        } catch (e: Exception) {
            logger.error("Failed to update chat status between $userId and $otherUserId to $status", e)
            false
        }
    }
}