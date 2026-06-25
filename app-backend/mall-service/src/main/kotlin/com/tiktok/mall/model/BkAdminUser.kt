package com.tiktok.mall.model

import java.time.LocalDateTime
import javax.persistence.*

@Entity
@Table(name = "bk_admin_users")
data class BkAdminUser(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "username", nullable = false, unique = true)
    val username: String = "",

    @Column(name = "display_name")
    val displayName: String? = null,

    @Column(name = "email")
    val email: String? = null,

    @Column(name = "role")
    val role: String = "reviewer",

    @Column(name = "is_active")
    val isActive: Boolean = true,

    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null,

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null
)

