package com.tiktok.chat.controller

import com.tiktok.chat.websocket.ChatWebSocketHandler
import com.tiktok.common.model.ApiResponse
import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.*

/**
 * WebSocket通知控制器
 * 处理来自其他服务的WebSocket推送请求
 */
@RestController
@RequestMapping("/chat/websocket")
class WebSocketNotificationController(
    private val chatWebSocketHandler: ChatWebSocketHandler
) {
    private val logger = LoggerFactory.getLogger(WebSocketNotificationController::class.java)

    /**
     * 通知用户关系变化
     */
    @PostMapping("/notify/user-relation-changed")
    fun notifyUserRelationChanged(@RequestBody request: UserRelationChangedRequest): ApiResponse<Any> {
        return try {
            logger.info("Received user relation change notification: ${request.targetUserId}, ${request.relationType}, ${request.affectedUserId}")
            chatWebSocketHandler.notifyUserRelationChange(request.targetUserId, request.relationType, request.affectedUserId)
            ApiResponse.success(mapOf("message" to "Notification sent successfully"))
        } catch (e: Exception) {
            logger.error("Failed to send user relation change notification", e)
            ApiResponse.error("Failed to send notification: ${e.message}")
        }
    }

    /**
     * 通知新聊天可用
     */
    @PostMapping("/notify/new-chat-available")
    fun notifyNewChatAvailable(@RequestBody request: NewChatAvailableRequest): ApiResponse<Any> {
        return try {
            logger.info("Received new chat available notification: ${request.targetUserId}, ${request.senderId}")
            chatWebSocketHandler.notifyNewChatAvailable(request.targetUserId, request.senderId, request.messageContent)
            ApiResponse.success(mapOf("message" to "Notification sent successfully"))
        } catch (e: Exception) {
            logger.error("Failed to send new chat available notification", e)
            ApiResponse.error("Failed to send notification: ${e.message}")
        }
    }

    /**
     * 通知聊天请求
     */
    @PostMapping("/notify/chat-request-received")
    fun notifyChatRequestReceived(@RequestBody request: ChatRequestReceivedRequest): ApiResponse<Any> {
        return try {
            logger.info("Received chat request notification: ${request.targetUserId}, ${request.requesterId}")
            chatWebSocketHandler.notifyChatRequestReceived(request.targetUserId, request.requesterId)
            ApiResponse.success(mapOf("message" to "Notification sent successfully"))
        } catch (e: Exception) {
            logger.error("Failed to send chat request notification", e)
            ApiResponse.error("Failed to send notification: ${e.message}")
        }
    }

    /**
     * 通知消息页面更新
     */
    @PostMapping("/notify/message-page-update")
    fun notifyMessagePageUpdate(@RequestBody request: MessagePageUpdateRequest): ApiResponse<Any> {
        return try {
            logger.info("Received message page update notification: ${request.targetUserId}, ${request.updateType}")
            chatWebSocketHandler.notifyMessagePageUpdate(request.targetUserId, request.updateType)
            ApiResponse.success(mapOf("message" to "Notification sent successfully"))
        } catch (e: Exception) {
            logger.error("Failed to send message page update notification", e)
            ApiResponse.error("Failed to send notification: ${e.message}")
        }
    }
}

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