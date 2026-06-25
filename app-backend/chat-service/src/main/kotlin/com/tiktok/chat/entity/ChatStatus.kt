package com.tiktok.chat.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 聊天状态实体
 */
@Entity
@Table(name = "chat_status")
data class ChatStatus(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(name = "other_user_id", nullable = false)
    val otherUserId: Long,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    val status: ChatStatusType,

    @Column(name = "last_message_time")
    val lastMessageTime: LocalDateTime? = null,

    @Column(name = "message_count", nullable = false)
    val messageCount: Int = 0,

    @Column(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at")
    val updatedAt: LocalDateTime = LocalDateTime.now()
)