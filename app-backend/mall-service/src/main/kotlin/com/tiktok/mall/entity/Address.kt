package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.Column
import javax.persistence.Entity
import javax.persistence.GeneratedValue
import javax.persistence.GenerationType
import javax.persistence.Id
import javax.persistence.Table

/**
 * 用户收货地址实体，对应表 `addresses`
 */
@Entity
@Table(name = "addresses")
data class Address(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(nullable = false)
    val recipient: String,

    @Column(nullable = false)
    val phone: String,

    @Column
    val province: String? = null,

    @Column
    val city: String? = null,

    @Column
    val district: String? = null,

    @Column(nullable = false)
    val address: String,

    @Column(name = "postal_code")
    val postalCode: String? = null,

    @Column(name = "is_default")
    val isDefault: Int = 0,

    @Column(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at")
    val updatedAt: LocalDateTime = LocalDateTime.now()
) {
    /**
     * Hibernate 需要无参构造函数来实例化实体
     */
    constructor() : this(
        id = 0,
        userId = 0,
        recipient = "",
        phone = "",
        province = null,
        city = null,
        district = null,
        address = "",
        postalCode = null,
        isDefault = 0,
        createdAt = LocalDateTime.now(),
        updatedAt = LocalDateTime.now()
    )
}
