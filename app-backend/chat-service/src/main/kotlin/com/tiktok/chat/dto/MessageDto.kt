package com.tiktok.chat.dto

import com.tiktok.chat.entity.Message
import java.time.LocalDateTime

/**
 * 消息数据传输对象
 */
data class MessageDto(
    val id: Long,
    val senderId: Long,
    val receiverId: Long,
    val content: String,
    val messageType: Int,
    val videoId: Long? = null,
    val isRead: Boolean,
    val readAt: LocalDateTime?,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime
) {
    companion object {
        fun fromEntity(message: Message): MessageDto {
            return MessageDto(
                id = message.id,
                senderId = message.senderId,
                receiverId = message.receiverId,
                content = message.content,
                messageType = message.messageType,
                videoId = message.videoId,
                isRead = message.isRead,
                readAt = message.readAt,
                createdAt = message.createdAt,
                updatedAt = message.updatedAt
            )
        }
    }
}

/**
 * 发送消息请求
 */
data class SendMessageRequest(
    val senderId: Long,
    val receiverId: Long,
    val content: String,
    val messageType: Int = 1,
    val videoId: Long? = null
)

/**
 * 消息响应
 */
data class MessageResponse(
    val message: MessageDto,
    val conversationKey: String
)

/**
 * 批量消息响应
 */
data class MessagesResponse(
    val messages: List<MessageDto>,
    val totalCount: Long,
    val hasMore: Boolean
)