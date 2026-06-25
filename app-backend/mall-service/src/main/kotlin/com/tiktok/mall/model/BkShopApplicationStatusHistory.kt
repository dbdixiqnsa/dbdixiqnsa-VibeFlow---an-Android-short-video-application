package com.tiktok.mall.model

import java.time.LocalDateTime
import javax.persistence.*

@Entity
@Table(name = "bk_shop_application_status_history")
data class BkShopApplicationStatusHistory(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "application_id", nullable = false)
    val applicationId: Long = 0,

    @Column(name = "operator_admin_id")
    val operatorAdminId: Long? = null,

    @Column(name = "from_status")
    val fromStatus: String? = null,

    @Column(name = "to_status")
    val toStatus: String = "",

    @Column(name = "reason", columnDefinition = "TEXT")
    val reason: String? = null,

    @Column(name = "note", columnDefinition = "TEXT")
    val note: String? = null,

    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null
)

