package com.tiktok.ai.entity

import java.time.LocalDateTime
import jakarta.persistence.*

/**
 * 商家实体，对应数据库表 `stores`
 */
@Entity
@Table(name = "stores")
class Store {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "application_id")
    var applicationId: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "name", nullable = false)
    lateinit var name: String

    @Column(name = "logo_url")
    var logoUrl: String? = null

    @Column(name = "description", columnDefinition = "TEXT")
    var description: String? = null

    @Column(name = "status")
    var status: String = "ACTIVE"

    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null

    constructor()
}
