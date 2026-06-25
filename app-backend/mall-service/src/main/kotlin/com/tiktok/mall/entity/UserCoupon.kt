package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 用户优惠券实体，对应数据库表 `user_coupons`
 */
@Entity
@Table(name = "user_coupons")
class UserCoupon {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "coupon_id", nullable = false)
    var couponId: Long = 0

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: UserCouponStatus = UserCouponStatus.UNUSED

    @Column(name = "received_at")
    var receivedAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "used_at")
    var usedAt: LocalDateTime? = null

    @Column(name = "used_order_id")
    var usedOrderId: Long? = null

    @Column(name = "expire_at")
    var expireAt: LocalDateTime? = null

    @Column(name = "is_permanent", columnDefinition = "TINYINT DEFAULT 0")
    var isPermanent: Boolean = false

    // 关联优惠券信息（非持久化字段）
    @Transient
    var coupon: Coupon? = null

    constructor()

    constructor(
        id: Long = 0,
        userId: Long,
        couponId: Long,
        status: UserCouponStatus = UserCouponStatus.UNUSED,
        receivedAt: LocalDateTime = LocalDateTime.now(),
        usedAt: LocalDateTime? = null,
        usedOrderId: Long? = null,
        expireAt: LocalDateTime? = null,
        isPermanent: Boolean = false
    ) {
        this.id = id
        this.userId = userId
        this.couponId = couponId
        this.status = status
        this.receivedAt = receivedAt
        this.usedAt = usedAt
        this.usedOrderId = usedOrderId
        this.expireAt = expireAt
        this.isPermanent = isPermanent
    }
}

enum class UserCouponStatus {
    UNUSED,  // 未使用（可用）
    FROZEN,  // 冻结/预留（订单占用，待支付）
    USED,    // 已使用（支付成功）
    EXPIRED  // 已过期
}
