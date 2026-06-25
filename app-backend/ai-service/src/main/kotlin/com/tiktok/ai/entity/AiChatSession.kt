package com.tiktok.ai.entity

import java.time.LocalDateTime
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * AI聊天会话实体，对应数据库表 `ai_chat_sessions`
 */
@Entity
@Table(name = "ai_chat_sessions")
class AiChatSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(length = 255)
    var title: String = "New Chat"

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    // JPA需要的无参构造函数
    constructor()

    constructor(
        id: Long = 0,
        userId: Long,
        title: String = "New Chat",
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) {
        this.id = id
        this.userId = userId
        this.title = title
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }
}
