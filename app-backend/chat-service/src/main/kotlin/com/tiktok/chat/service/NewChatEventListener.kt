package com.tiktok.chat.service

import com.tiktok.chat.websocket.ChatWebSocketHandler
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * 新聊天事件监听器
 * 监听新聊天事件并推送WebSocket通知
 */
@Component
class NewChatEventListener(
    private val chatWebSocketHandler: ChatWebSocketHandler
) {
    private val logger = LoggerFactory.getLogger(NewChatEventListener::class.java)

    @EventListener
    fun handleNewChatEvent(event: NewChatEvent) {
        try {
            logger.info("Handling new chat event: sender ${event.senderId} -> receiver ${event.receiverId}")

            // 推送新聊天可用通知给接收者
            chatWebSocketHandler.notifyNewChatAvailable(event.receiverId, event.senderId, event.messageContent)

            logger.info("Successfully notified receiver ${event.receiverId} about new chat from ${event.senderId}")
        } catch (e: Exception) {
            logger.error("Failed to handle new chat event", e)
        }
    }
}