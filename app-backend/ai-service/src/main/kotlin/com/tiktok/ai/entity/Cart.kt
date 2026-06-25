package com.tiktok.ai.entity

import java.time.LocalDateTime
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * 购物车实体，对应表 `carts`
 */
@Entity
@Table(name = "carts")
class Cart {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor()

    constructor(userId: Long) {
        this.userId = userId
        this.createdAt = LocalDateTime.now()
        this.updatedAt = LocalDateTime.now()
    }
}
