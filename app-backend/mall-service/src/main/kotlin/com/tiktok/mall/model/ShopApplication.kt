package com.tiktok.mall.model

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 开店申请实体
 */
@Entity
@Table(name = "shop_applications")
data class ShopApplication(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id", nullable = false)
    val userId: Long = 0,

    @Column(name = "merchant_type", nullable = false)
    val merchantType: String = "INDIVIDUAL",

    @Column(name = "store_name")
    val storeName: String? = null,

    @Column(name = "contact_name")
    val contactName: String? = null,

    @Column(name = "contact_phone")
    val contactPhone: String? = null,

    @Column(name = "contact_email")
    val contactEmail: String? = null,

    @Column(name = "business_license_no")
    val businessLicenseNo: String? = null,

    @Column(name = "legal_person_id")
    val legalPersonId: String? = null,

    @Column(name = "status")
    var status: String = "SUBMITTED",

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    var rejectionReason: String? = null,

    @Column(name = "assigned_reviewer_id")
    var assignedReviewerId: Long? = null,

    @Column(name = "submitted_at")
    var submittedAt: LocalDateTime? = null,

    @Column(name = "reviewed_at")
    var reviewedAt: LocalDateTime? = null,

    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null,

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null
)

