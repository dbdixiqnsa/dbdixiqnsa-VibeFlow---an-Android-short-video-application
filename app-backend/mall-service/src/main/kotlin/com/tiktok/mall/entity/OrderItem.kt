package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 订单项实体，对应表 `order_items`
 * 支持多商家订单、按商品发货和退款
 */
@Entity
@Table(name = "order_items")
class OrderItem() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "order_id", nullable = false)
    var orderId: Long = 0

    @Column(name = "sku_id")
    var skuId: Long? = null

    @Column(name = "product_id", nullable = false)
    var productId: Long = 0

    // 多商家支持：店铺ID
    @Column(name = "store_id")
    var storeId: Long? = null

    // 商品信息快照
    @Column(name = "product_title")
    var productTitle: String? = null

    @Column(name = "product_image")
    var productImage: String? = null

    @Column(name = "sku_attrs")
    var skuAttrs: String? = null

    @Column(nullable = false)
    var quantity: Int = 1

    @Column(name = "unit_price", precision = 12, scale = 2, nullable = false)
    var unitPrice: BigDecimal = BigDecimal.ZERO

    @Column(name = "total_price", precision = 12, scale = 2, nullable = false)
    var totalPrice: BigDecimal = BigDecimal.ZERO

    // 发货状态
    @Enumerated(EnumType.STRING)
    @Column(name = "shipping_status")
    var shippingStatus: ItemShippingStatus = ItemShippingStatus.PENDING

    @Column(name = "shipped_at")
    var shippedAt: LocalDateTime? = null

    @Column(name = "delivered_at")
    var deliveredAt: LocalDateTime? = null

    // 是否已评价
    @Column(name = "reviewed")
    var reviewed: Boolean = false

    // 物流信息
    @Column(name = "tracking_company")
    var trackingCompany: String? = null

    @Column(name = "tracking_number")
    var trackingNumber: String? = null

    @Column(name = "logistics_info", columnDefinition = "JSON")
    var logisticsInfo: String? = null

    // 退款状态
    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status")
    var refundStatus: ItemRefundStatus = ItemRefundStatus.NONE

    @Column(name = "refund_request_id")
    var refundRequestId: Long? = null  // 关联到 refund_items 表的父退款申请

    // 已退款数量（用于部分退款场景）
    @Column(name = "refund_quantity")
    var refundQuantity: Int = 0

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        orderId: Long,
        skuId: Long?,
        productId: Long,
        storeId: Long? = null,
        productTitle: String? = null,
        productImage: String? = null,
        skuAttrs: String? = null,
        quantity: Int = 1,
        unitPrice: BigDecimal = BigDecimal.ZERO,
        totalPrice: BigDecimal = BigDecimal.ZERO,
        shippingStatus: ItemShippingStatus = ItemShippingStatus.PENDING,
        refundStatus: ItemRefundStatus = ItemRefundStatus.NONE,
        refundQuantity: Int = 0,
        reviewed: Boolean = false,
        createdAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.orderId = orderId
        this.skuId = skuId
        this.productId = productId
        this.storeId = storeId
        this.productTitle = productTitle
        this.productImage = productImage
        this.skuAttrs = skuAttrs
        this.quantity = quantity
        this.unitPrice = unitPrice
        this.totalPrice = totalPrice
        this.shippingStatus = shippingStatus
        this.refundStatus = refundStatus
        this.refundQuantity = refundQuantity
        this.reviewed = reviewed
        this.createdAt = createdAt
    }

    /**
     * 模拟 data class 的 copy 方法
     */
    fun copy(
        id: Long = this.id,
        orderId: Long = this.orderId,
        skuId: Long? = this.skuId,
        productId: Long = this.productId,
        storeId: Long? = this.storeId,
        productTitle: String? = this.productTitle,
        productImage: String? = this.productImage,
        skuAttrs: String? = this.skuAttrs,
        quantity: Int = this.quantity,
        unitPrice: BigDecimal = this.unitPrice,
        totalPrice: BigDecimal = this.totalPrice,
        shippingStatus: ItemShippingStatus = this.shippingStatus,
        shippedAt: LocalDateTime? = this.shippedAt,
        deliveredAt: LocalDateTime? = this.deliveredAt,
        reviewed: Boolean = this.reviewed,
        trackingCompany: String? = this.trackingCompany,
        trackingNumber: String? = this.trackingNumber,
        logisticsInfo: String? = this.logisticsInfo,
        refundStatus: ItemRefundStatus = this.refundStatus,
        refundRequestId: Long? = this.refundRequestId,
        refundQuantity: Int = this.refundQuantity,
        createdAt: LocalDateTime = this.createdAt,
        updatedAt: LocalDateTime = this.updatedAt
    ): OrderItem {
        return OrderItem(
            id = id,
            orderId = orderId,
            skuId = skuId,
            productId = productId,
            storeId = storeId,
            productTitle = productTitle,
            productImage = productImage,
            skuAttrs = skuAttrs,
            quantity = quantity,
            unitPrice = unitPrice,
            totalPrice = totalPrice,
            shippingStatus = shippingStatus,
            refundStatus = refundStatus,
            refundQuantity = refundQuantity,
            reviewed = reviewed,
            createdAt = createdAt
        ).also {
            it.shippedAt = shippedAt
            it.deliveredAt = deliveredAt
            it.trackingCompany = trackingCompany
            it.trackingNumber = trackingNumber
            it.logisticsInfo = logisticsInfo
            it.refundRequestId = refundRequestId
            it.updatedAt = updatedAt
        }
    }
}

/**
 * 订单项发货状态枚举
 */
enum class ItemShippingStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待发货"),
    PREPARING("PREPARING", "准备中"),
    SHIPPED("SHIPPED", "已发货"),
    DELIVERED("DELIVERED", "已送达"),
    RECEIVED("RECEIVED", "已收货");

    companion object {
        fun fromValue(value: String): ItemShippingStatus {
            return entries.find { it.value == value } ?: PENDING
        }
    }
}

/**
 * 订单项退款状态枚举
 */
enum class ItemRefundStatus(val value: String, val displayName: String) {
    NONE("NONE", "无退款"),
    REQUESTED("REQUESTED", "已申请退款"),
    APPROVED("APPROVED", "已批准"),
    REJECTED("REJECTED", "已拒绝"),
    REFUNDED("REFUNDED", "已退款");

    companion object {
        fun fromValue(value: String): ItemRefundStatus {
            return entries.find { it.value == value } ?: NONE
        }
    }
}