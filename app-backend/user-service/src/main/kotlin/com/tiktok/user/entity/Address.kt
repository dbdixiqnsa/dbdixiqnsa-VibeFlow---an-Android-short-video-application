package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 用户收货地址实体类
 */
@Entity
@Table(name = "addresses", indexes = [
    Index(name = "idx_user_id", columnList = "user_id")
])
class Address() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "recipient", nullable = false, length = 100)
    var recipient: String = ""

    @Column(name = "phone", nullable = false, length = 30)
    var phone: String = ""

    @Column(name = "province", length = 100)
    var province: String? = null

    @Column(name = "city", length = 100)
    var city: String? = null

    @Column(name = "district", length = 100)
    var district: String? = null

    @Column(name = "address", nullable = false, columnDefinition = "TEXT")
    var address: String = ""

    @Column(name = "postal_code", length = 20)
    var postalCode: String? = null

    @Column(name = "is_default", columnDefinition = "TINYINT DEFAULT 0")
    var isDefault: Int = 0

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        userId: Long,
        recipient: String,
        phone: String,
        province: String? = null,
        city: String? = null,
        district: String? = null,
        address: String,
        postalCode: String? = null,
        isDefault: Int = 0,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.userId = userId
        this.recipient = recipient
        this.phone = phone
        this.province = province
        this.city = city
        this.district = district
        this.address = address
        this.postalCode = postalCode
        this.isDefault = isDefault
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }

    /**
     * 获取完整地址
     */
    fun getFullAddress(): String {
        return buildString {
            province?.let { append(it) }
            city?.let { append(it) }
            district?.let { append(it) }
            append(address)
        }
    }

    /**
     * 检查是否是默认地址
     */
    fun isDefaultAddress(): Boolean = isDefault == 1
}
