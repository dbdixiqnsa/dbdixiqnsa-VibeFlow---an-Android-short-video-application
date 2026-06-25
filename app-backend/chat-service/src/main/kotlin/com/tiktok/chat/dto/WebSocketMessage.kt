package com.tiktok.chat.dto

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import java.time.LocalDateTime

/**
 * WebSocket消息基类
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.PROPERTY,
    property = "type"
)
@JsonSubTypes(
    JsonSubTypes.Type(value = ChatMessage::class, name = "chat"),
    JsonSubTypes.Type(value = TypingMessage::class, name = "typing"),
    JsonSubTypes.Type(value = ReadMessage::class, name = "read"),
    JsonSubTypes.Type(value = OnlineStatusMessage::class, name = "online_status"),
    JsonSubTypes.Type(value = HeartbeatMessage::class, name = "heartbeat"),
    JsonSubTypes.Type(value = ErrorMessage::class, name = "error")
)
sealed class WebSocketMessage {
    abstract val timestamp: LocalDateTime
}

/**
 * 聊天消息
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class ChatMessage(
    val messageId: Long = 0,
    val senderId: Long = 0,
    val receiverId: Long = 0,
    val content: String = "",
    val messageType: Int = 1,
    val isMerchant: Boolean = false, // 标识是否为商家-用户会话
    // 可选：明确标注发送者是否为商家（由客户端在发送时提供）。优先使用此字段判断谁是商家，兼容老客户端时为空。
    val senderIsMerchant: Boolean? = null,
    // 可选的客户端本地消息 ID，用于客户端本地回显与替换（例如 UUID）
    val clientMessageId: String? = null,
    override val timestamp: LocalDateTime = LocalDateTime.now()
) : WebSocketMessage()

/**
 * 正在输入消息
 */
data class TypingMessage(
    val senderId: Long,
    val receiverId: Long,
    val isTyping: Boolean,
    override val timestamp: LocalDateTime = LocalDateTime.now()
) : WebSocketMessage()

/**
 * 已读消息
 */
data class ReadMessage(
    val readerId: Long,
    val senderId: Long,
    val messageIds: List<Long>,
    override val timestamp: LocalDateTime = LocalDateTime.now()
) : WebSocketMessage()

/**
 * 在线状态消息
 */
data class OnlineStatusMessage(
    val userId: Long,
    val status: String, // "online", "offline", "away"
    val lastSeen: LocalDateTime? = null,
    override val timestamp: LocalDateTime = LocalDateTime.now()
) : WebSocketMessage()

/**
 * 心跳消息
 */
data class HeartbeatMessage(
    val userId: Long,
    override val timestamp: LocalDateTime = LocalDateTime.now()
) : WebSocketMessage()

/**
 * 错误消息
 */
data class ErrorMessage(
    val errorCode: String,
    val errorMessage: String,
    override val timestamp: LocalDateTime = LocalDateTime.now()
) : WebSocketMessage()

/**
 * WebSocket响应消息
 */
data class WebSocketResponse(
    val type: String,
    val data: Any,
    val timestamp: LocalDateTime = LocalDateTime.now()
) {
    companion object {
        fun success(data: Any): WebSocketResponse {
            return WebSocketResponse("success", data)
        }

        fun error(errorCode: String, errorMessage: String): WebSocketResponse {
            return WebSocketResponse("error", ErrorMessage(errorCode, errorMessage))
        }

        fun message(message: WebSocketMessage): WebSocketResponse {
            // 移除 "Message" 后缀并转小写
            val typeName = message.javaClass.simpleName.removeSuffix("Message").lowercase()
            return WebSocketResponse(typeName, message)
        }
    }
}