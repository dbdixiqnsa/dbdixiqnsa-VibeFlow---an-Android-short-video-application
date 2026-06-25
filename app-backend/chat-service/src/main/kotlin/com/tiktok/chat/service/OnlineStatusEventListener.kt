package com.tiktok.chat.service

import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component

/**
 * 在线状态变更事件监听器
 */
@Component
open class OnlineStatusEventListener(
    private val webSocketService: WebSocketService
) {

    private val logger = LoggerFactory.getLogger(OnlineStatusEventListener::class.java)

    /**
     * 处理在线状态变更事件 (暂时移除异步执行)
     */
    @EventListener
    fun handleOnlineStatusChange(event: OnlineStatusChangeEvent) {
        try {
            // 广播状态变化到WebSocket客户端
            webSocketService.broadcastOnlineStatus(event.userId, event.status.name.lowercase())
            logger.debug("Broadcasted online status change for user ${event.userId}: ${event.status}")
        } catch (e: Exception) {
            logger.error("Failed to broadcast online status change for user ${event.userId}", e)
        }
    }
}