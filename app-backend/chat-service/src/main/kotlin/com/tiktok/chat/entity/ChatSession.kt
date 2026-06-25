package com.tiktok.chat.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 聊天会话实体类
 * 记录用户之间的聊天会话信息
 */
@Entity
@Table(name = "chat_sessions", indexes = [
    Index(name = "idx_user1_sessions", columnList = "user1_id, last_message_time DESC"),
    Index(name = "idx_user2_sessions", columnList = "user2_id, last_message_time DESC"),
    Index(name = "idx_session_users", columnList = "user1_id, user2_id", unique = true)
])
data class ChatSession(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user1_id", nullable = false)
    val user1Id: Long,

    @Column(name = "user2_id", nullable = false)
    val user2Id: Long,

    @Column(name = "last_message_id")
    val lastMessageId: Long? = null,

    @Column(name = "last_message_content", columnDefinition = "TEXT")
    val lastMessageContent: String? = null,

    @Column(name = "last_message_time")
    val lastMessageTime: LocalDateTime? = null,

    @Column(name = "unread_count_user1", nullable = false)
    val unreadCountUser1: Int = 0,

    @Column(name = "unread_count_user2", nullable = false)
    val unreadCountUser2: Int = 0,

    @Column(name = "is_active", nullable = false)
    val isActive: Boolean = true,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    val updatedAt: LocalDateTime = LocalDateTime.now()
) {
    // 获取另一个用户的ID
    fun getOtherUserId(currentUserId: Long): Long {
        return if (currentUserId == user1Id) user2Id else user1Id
    }

    // 获取当前用户的未读消息数
    fun getUnreadCountForUser(userId: Long): Int {
        return if (userId == user1Id) unreadCountUser1 else unreadCountUser2
    }

    // 增加用户的未读消息数
    fun incrementUnreadCount(userId: Long): ChatSession {
        return if (userId == user1Id) {
            this.copy(unreadCountUser1 = unreadCountUser1 + 1, updatedAt = LocalDateTime.now())
        } else {
            this.copy(unreadCountUser2 = unreadCountUser2 + 1, updatedAt = LocalDateTime.now())
        }
    }

    // 重置用户的未读消息数
    fun resetUnreadCount(userId: Long): ChatSession {
        return if (userId == user1Id) {
            this.copy(unreadCountUser1 = 0, updatedAt = LocalDateTime.now())
        } else {
            this.copy(unreadCountUser2 = 0, updatedAt = LocalDateTime.now())
        }
    }

    // 更新最后一条消息
    fun updateLastMessage(message: Message): ChatSession {
        return this.copy(
            lastMessageId = message.id,
            lastMessageContent = message.content,
            lastMessageTime = message.createdAt,
            updatedAt = LocalDateTime.now()
        )
    }

    // 获取会话标识
    fun getSessionKey(): String {
        val u1 = minOf(user1Id, user2Id)
        val u2 = maxOf(user1Id, user2Id)
        return "$u1-$u2"
    }
}