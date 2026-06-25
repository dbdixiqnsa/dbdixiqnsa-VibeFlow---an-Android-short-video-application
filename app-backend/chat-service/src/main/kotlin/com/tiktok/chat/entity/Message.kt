package com.tiktok.chat.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 聊天消息实体类
 */
@Entity
@Table(name = "messages", indexes = [
    Index(name = "idx_sender_receiver", columnList = "sender_id, receiver_id"),
    Index(name = "idx_receiver_created", columnList = "receiver_id, created_at"),
    Index(name = "idx_sender_created", columnList = "sender_id, created_at"),
    Index(name = "idx_sender_time", columnList = "sender_id, created_at"),
    Index(name = "idx_receiver_time", columnList = "receiver_id, created_at"),
    Index(name = "idx_conversation", columnList = "sender_id, receiver_id, created_at")
])
data class Message(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "sender_id", nullable = false)
    val senderId: Long,

    @Column(name = "receiver_id", nullable = false)
    val receiverId: Long,

    @Column(nullable = false, columnDefinition = "TEXT")
    val content: String,

    @Column(name = "message_type", nullable = false)
    val messageType: Int = 1, // 1-文本消息, 2-图片消息, 3-视频分享, 4-系统消息

    @Column(name = "video_id")
    val videoId: Long? = null, // 关联视频ID（仅视频消息时使用）

    @Column(name = "image_url", length = 500)
    val imageUrl: String? = null, // 图片消息URL

    @Column(name = "is_read", nullable = false, columnDefinition = "TINYINT DEFAULT 0")
    val isRead: Boolean = false,

    @Column(name = "read_at")
    val readAt: LocalDateTime? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    val updatedAt: LocalDateTime = LocalDateTime.now()
) {
    // 更新已读状态
    fun markAsRead(): Message {
        return this.copy(isRead = true, readAt = LocalDateTime.now(), updatedAt = LocalDateTime.now())
    }

    // 获取对话标识（两个用户ID的组合，用于唯一标识对话）
    fun getConversationKey(): String {
        val user1 = minOf(senderId, receiverId)
        val user2 = maxOf(senderId, receiverId)
        return "$user1-$user2"
    }
}