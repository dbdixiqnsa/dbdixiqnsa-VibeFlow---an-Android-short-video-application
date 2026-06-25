package com.tiktok.ai.entity

import java.time.LocalDateTime
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * AI聊天消息实体，对应数据库表 `ai_chat_messages`
 */
@Entity
@Table(name = "ai_chat_messages")
class AiChatMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "session_id", nullable = false)
    var sessionId: Long = 0

    @Column(nullable = false, length = 20)
    lateinit var role: String

    @Column(columnDefinition = "TEXT", nullable = false)
    lateinit var content: String

    @Column(name = "products", columnDefinition = "JSON")
    var products: String? = null

    @Column(name = "stores", columnDefinition = "JSON")
    var stores: String? = null

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    // JPA需要的无参构造函数
    constructor()

    constructor(
        id: Long = 0,
        sessionId: Long,
        role: String,
        content: String,
        products: String? = null,
        stores: String? = null,
        createdAt: LocalDateTime = LocalDateTime.now()
    ) {
        this.id = id
        this.sessionId = sessionId
        this.role = role
        this.content = content
        this.products = products
        this.stores = stores
        this.createdAt = createdAt
    }
}
