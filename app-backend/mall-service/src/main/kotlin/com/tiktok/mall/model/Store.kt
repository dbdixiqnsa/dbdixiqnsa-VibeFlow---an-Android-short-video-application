package com.tiktok.mall.model

import java.time.LocalDateTime
import javax.persistence.*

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

    // JPA需要的无参构造函数
    constructor()

    // 主要的构造函数
    constructor(
        id: Long = 0,
        applicationId: Long? = null,
        userId: Long = 0,
        name: String,
        logoUrl: String? = null,
        description: String? = null,
        status: String = "ACTIVE",
        createdAt: LocalDateTime? = null,
        updatedAt: LocalDateTime? = null
    ) {
        this.id = id
        this.applicationId = applicationId
        this.userId = userId
        this.name = name
        this.logoUrl = logoUrl
        this.description = description
        this.status = status
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }
}

