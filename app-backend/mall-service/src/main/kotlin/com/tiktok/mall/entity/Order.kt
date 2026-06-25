package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 订单实体，对应表 `orders`
 * 支持多商家合并订单
 */
@Entity
@Table(name = "orders")
class Order() {  // 无参构造函数，供 JPA/Hibernate 使用

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "order_no", nullable = false, unique = true)
    var orderNo: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "total_amount", precision = 12, scale = 2, nullable = false)
    var totalAmount: BigDecimal = BigDecimal.ZERO

    @Column(name = "paid_amount", precision = 12, scale = 2, nullable = false)
    var paidAmount: BigDecimal = BigDecimal.ZERO

    @Column(nullable = false)
    var status: String = "PENDING"

    @Column(name = "payment_method")
    var paymentMethod: String? = null

    @Column(name = "shipping_address_id")
    var shippingAddressId: Long? = null

    @Column(columnDefinition = "TEXT")
    var remark: String? = null

    @Column(name = "shipping_fee", precision = 12, scale = 2)
    var shippingFee: BigDecimal = BigDecimal.ZERO

    @Column(name = "shipping_recipient")
    var shippingRecipient: String? = null

    @Column(name = "shipping_phone")
    var shippingPhone: String? = null

    @Column(name = "shipping_address_text", columnDefinition = "VARCHAR(500)")
    var shippingAddressText: String? = null

    @Column(name = "shipping_postal_code")
    var shippingPostalCode: String? = null

    @Column(name = "store_id")
    var storeId: Long? = null  // 保留用于单店铺订单兼容

    // 优惠券相关
    @Column(name = "coupon_id")
    var couponId: Long? = null

    @Column(name = "coupon_discount", precision = 12, scale = 2)
    var couponDiscount: BigDecimal = BigDecimal.ZERO

    // 多商家订单支持
    @Column(name = "order_type")
    var orderType: String = "NORMAL"  // NORMAL=普通单店铺订单, MERGE=合并多店铺订单

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "expire_at")
    var expireAt: LocalDateTime? = null

    @Column(name = "alipay_trade_no")
    var alipayTradeNo: String? = null

    /**
     * 全参构造函数
     */
    constructor(
        id: Long = 0,
        orderNo: String,
        userId: Long,
        totalAmount: BigDecimal = BigDecimal.ZERO,
        paidAmount: BigDecimal = BigDecimal.ZERO,
        status: String = "PENDING",
        paymentMethod: String? = null,
        shippingAddressId: Long? = null,
        remark: String? = null,
        shippingFee: BigDecimal = BigDecimal.ZERO,
        shippingRecipient: String? = null,
        shippingPhone: String? = null,
        shippingAddressText: String? = null,
        shippingPostalCode: String? = null,
        storeId: Long? = null,
        couponId: Long? = null,
        couponDiscount: BigDecimal = BigDecimal.ZERO,
        orderType: String = "NORMAL",
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now(),
        expireAt: LocalDateTime? = null,
        alipayTradeNo: String? = null
    ) : this() {
        this.id = id
        this.orderNo = orderNo
        this.userId = userId
        this.totalAmount = totalAmount
        this.paidAmount = paidAmount
        this.status = status
        this.paymentMethod = paymentMethod
        this.shippingAddressId = shippingAddressId
        this.remark = remark
        this.shippingFee = shippingFee
        this.shippingRecipient = shippingRecipient
        this.shippingPhone = shippingPhone
        this.shippingAddressText = shippingAddressText
        this.shippingPostalCode = shippingPostalCode
        this.storeId = storeId
        this.couponId = couponId
        this.couponDiscount = couponDiscount
        this.orderType = orderType
        this.createdAt = createdAt
        this.updatedAt = updatedAt
        this.expireAt = expireAt
        this.alipayTradeNo = alipayTradeNo
    }

    /**
     * 模拟 data class 的 copy 方法
     */
    fun copy(
        id: Long = this.id,
        orderNo: String = this.orderNo,
        userId: Long = this.userId,
        totalAmount: BigDecimal = this.totalAmount,
        paidAmount: BigDecimal = this.paidAmount,
        status: String = this.status,
        paymentMethod: String? = this.paymentMethod,
        shippingAddressId: Long? = this.shippingAddressId,
        remark: String? = this.remark,
        shippingFee: BigDecimal = this.shippingFee,
        shippingRecipient: String? = this.shippingRecipient,
        shippingPhone: String? = this.shippingPhone,
        shippingAddressText: String? = this.shippingAddressText,
        shippingPostalCode: String? = this.shippingPostalCode,
        storeId: Long? = this.storeId,
        couponId: Long? = this.couponId,
        couponDiscount: BigDecimal = this.couponDiscount,
        orderType: String = this.orderType,
        createdAt: LocalDateTime = this.createdAt,
        updatedAt: LocalDateTime = this.updatedAt,
        expireAt: LocalDateTime? = this.expireAt,
        alipayTradeNo: String? = this.alipayTradeNo
    ): Order {
        return Order(
            id = id,
            orderNo = orderNo,
            userId = userId,
            totalAmount = totalAmount,
            paidAmount = paidAmount,
            status = status,
            paymentMethod = paymentMethod,
            shippingAddressId = shippingAddressId,
            remark = remark,
            shippingFee = shippingFee,
            shippingRecipient = shippingRecipient,
            shippingPhone = shippingPhone,
            shippingAddressText = shippingAddressText,
            shippingPostalCode = shippingPostalCode,
            storeId = storeId,
            couponId = couponId,
            couponDiscount = couponDiscount,
            orderType = orderType,
            createdAt = createdAt,
            updatedAt = updatedAt,
            expireAt = expireAt,
            alipayTradeNo = alipayTradeNo
        )
    }
}

