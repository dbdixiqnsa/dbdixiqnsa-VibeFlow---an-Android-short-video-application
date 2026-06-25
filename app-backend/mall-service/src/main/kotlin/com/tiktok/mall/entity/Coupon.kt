package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 优惠券实体，对应数据库表 `coupons`
 */
@Entity
@Table(name = "coupons")
class Coupon {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(nullable = false, length = 100)
    lateinit var name: String

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    lateinit var type: CouponType

    @Column(name = "threshold_amount", precision = 12, scale = 2)
    var thresholdAmount: BigDecimal = BigDecimal.ZERO

    @Column(name = "discount_value", precision = 12, scale = 2, nullable = false)
    lateinit var discountValue: BigDecimal

    @Column(name = "max_discount_amount", precision = 12, scale = 2)
    var maxDiscountAmount: BigDecimal? = null

    @Column(name = "total_count")
    var totalCount: Int? = null

    @Column(name = "claimed_count")
    var claimedCount: Int = 0

    @Column(name = "start_time")
    var startTime: LocalDateTime? = null

    @Column(name = "end_time")
    var endTime: LocalDateTime? = null

    @Column(length = 500)
    var description: String? = null

    @Column(columnDefinition = "TINYINT DEFAULT 1")
    var status: Int = 1

    @Column(name = "is_new_user_only", columnDefinition = "TINYINT DEFAULT 0")
    var isNewUserOnly: Boolean = false

    @Column(name = "is_permanent", columnDefinition = "TINYINT DEFAULT 0")
    var isPermanent: Boolean = false

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor()

    constructor(
        id: Long = 0,
        name: String,
        type: CouponType,
        thresholdAmount: BigDecimal = BigDecimal.ZERO,
        discountValue: BigDecimal,
        maxDiscountAmount: BigDecimal? = null,
        totalCount: Int? = null,
        claimedCount: Int = 0,
        startTime: LocalDateTime? = null,
        endTime: LocalDateTime? = null,
        description: String? = null,
        status: Int = 1,
        isNewUserOnly: Boolean = false
    ) {
        this.id = id
        this.name = name
        this.type = type
        this.thresholdAmount = thresholdAmount
        this.discountValue = discountValue
        this.maxDiscountAmount = maxDiscountAmount
        this.totalCount = totalCount
        this.claimedCount = claimedCount
        this.startTime = startTime
        this.endTime = endTime
        this.description = description
        this.status = status
        this.isNewUserOnly = isNewUserOnly
    }
}

enum class CouponType {
    FULL_REDUCE,  // 满减券
    DISCOUNT       // 折扣券
}
