package com.tiktok.chat.service

import com.tiktok.chat.websocket.ChatWebSocketHandler
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * 新消息事件监听器
 * 监听新消息事件并推送WebSocket通知（用于实时更新消息页面）
 */
@Component
class NewMessageEventListener(
    private val chatWebSocketHandler: ChatWebSocketHandler
) {
    private val logger = LoggerFactory.getLogger(NewMessageEventListener::class.java)

    @EventListener
    fun handleNewMessageEvent(event: NewMessageEvent) {
        try {
            logger.info("=== NEW MESSAGE EVENT ===")
            logger.info("Handling new message event: sender ${event.senderId} -> receiver ${event.receiverId}")
            logger.info("Message content: ${event.messageContent}")

            // 推送消息页面更新通知给接收者（使用 message 保存后的 receiverId）
            try {
                logger.info("About to notify receiver ${event.receiverId} via WebSocket (using saved.receiverId)")
                // include merchant/store info if present on the event so clients can refresh merchant-specific unread counts
                chatWebSocketHandler.notifyMessagePageUpdate(event.receiverId, "new_message", event.merchantUserId, event.storeId)
                logger.info("Successfully notified receiver ${event.receiverId} about new message")
            } catch (e: Exception) {
                logger.error("Failed to notify receiver ${event.receiverId}", e)
            }

            // 推送消息页面更新通知给发送者（自己的消息页面也需要更新）
            logger.info("About to notify sender ${event.senderId} via WebSocket")
            chatWebSocketHandler.notifyMessagePageUpdate(event.senderId, "new_message", event.merchantUserId, event.storeId)
            logger.info("Successfully notified sender ${event.senderId} about new message")

            logger.info("=== END NEW MESSAGE EVENT ===")
        } catch (e: Exception) {
            logger.error("Failed to handle new message event", e)
        }
    }
}