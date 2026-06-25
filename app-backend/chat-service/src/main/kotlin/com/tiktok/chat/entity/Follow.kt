package com.tiktok.chat.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 关注实体
 */
@Entity
@Table(name = "follows")
data class Follow(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(name = "follow_user_id", nullable = false)
    val followUserId: Long,

    @Column(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now()
)