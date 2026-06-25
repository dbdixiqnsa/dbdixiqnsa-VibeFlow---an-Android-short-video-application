package com.tiktok.chat.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 拉黑实体
 */
@Entity
@Table(name = "blacklist")
data class Blacklist(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(name = "blocked_user_id", nullable = false)
    val blockedUserId: Long,

    @Column(name = "reason")
    val reason: String? = null,

    @Column(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at")
    val updatedAt: LocalDateTime = LocalDateTime.now()
)