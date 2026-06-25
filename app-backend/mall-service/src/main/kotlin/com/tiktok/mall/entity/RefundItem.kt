package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 退款商品明细实体，对应表 `refund_items`
 * 支持多商品部分退款，每个商品独立处理
 */
@Entity
@Table(name = "refund_items")
class RefundItem() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    // ==================== 关联关系 ====================
    @Column(name = "refund_request_id", nullable = false)
    var refundRequestId: Long = 0

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_request_id", insertable = false, updatable = false)
    var refundRequest: RefundRequest? = null

    @Column(name = "order_item_id", nullable = false)
    var orderItemId: Long = 0

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_item_id", insertable = false, updatable = false)
    var orderItem: OrderItem? = null

    @Column(name = "store_id", nullable = false)
    var storeId: Long = 0

    // ==================== 商品信息快照 ====================
    @Column(name = "product_id", nullable = false)
    var productId: Long = 0

    @Column(name = "sku_id")
    var skuId: Long? = null

    @Column(name = "product_title")
    var productTitle: String? = null

    @Column(name = "sku_attrs")
    var skuAttrs: String? = null

    // ==================== 退款金额明细 ====================
    @Column(nullable = false)
    var quantity: Int = 1

    @Column(name = "unit_price", precision = 12, scale = 2, nullable = false)
    var unitPrice: BigDecimal = BigDecimal.ZERO

    @Column(name = "subtotal", precision = 12, scale = 2, nullable = false)
    var subtotal: BigDecimal = BigDecimal.ZERO

    // ==================== 该商品的退款状态 ====================
    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status", nullable = false)
    var refundStatus: RefundItemStatus = RefundItemStatus.PENDING

    // ==================== 商家处理相关 ====================
    @Column(name = "merchant_remark", length = 500)
    var merchantRemark: String? = null

    @Column(name = "reviewed_by")
    var reviewedBy: Long? = null

    @Column(name = "reviewed_at")
    var reviewedAt: LocalDateTime? = null

    // ==================== 时间戳 ====================
    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    /**
     * 全参构造函数
     */
    constructor(
        id: Long = 0,
        refundRequestId: Long,
        orderItemId: Long,
        storeId: Long,
        productId: Long,
        skuId: Long? = null,
        productTitle: String? = null,
        skuAttrs: String? = null,
        quantity: Int = 1,
        unitPrice: BigDecimal = BigDecimal.ZERO,
        subtotal: BigDecimal = BigDecimal.ZERO,
        refundStatus: RefundItemStatus = RefundItemStatus.PENDING,
        merchantRemark: String? = null,
        reviewedBy: Long? = null,
        reviewedAt: LocalDateTime? = null,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.refundRequestId = refundRequestId
        this.orderItemId = orderItemId
        this.storeId = storeId
        this.productId = productId
        this.skuId = skuId
        this.productTitle = productTitle
        this.skuAttrs = skuAttrs
        this.quantity = quantity
        this.unitPrice = unitPrice
        this.subtotal = subtotal
        this.refundStatus = refundStatus
        this.merchantRemark = merchantRemark
        this.reviewedBy = reviewedBy
        this.reviewedAt = reviewedAt
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }

    /**
     * 模拟 data class 的 copy 方法
     */
    fun copy(
        id: Long = this.id,
        refundRequestId: Long = this.refundRequestId,
        orderItemId: Long = this.orderItemId,
        storeId: Long = this.storeId,
        productId: Long = this.productId,
        skuId: Long? = this.skuId,
        productTitle: String? = this.productTitle,
        skuAttrs: String? = this.skuAttrs,
        quantity: Int = this.quantity,
        unitPrice: BigDecimal = this.unitPrice,
        subtotal: BigDecimal = this.subtotal,
        refundStatus: RefundItemStatus = this.refundStatus,
        merchantRemark: String? = this.merchantRemark,
        reviewedBy: Long? = this.reviewedBy,
        reviewedAt: LocalDateTime? = this.reviewedAt,
        createdAt: LocalDateTime = this.createdAt,
        updatedAt: LocalDateTime = this.updatedAt
    ): RefundItem {
        return RefundItem(
            id = id,
            refundRequestId = refundRequestId,
            orderItemId = orderItemId,
            storeId = storeId,
            productId = productId,
            skuId = skuId,
            productTitle = productTitle,
            skuAttrs = skuAttrs,
            quantity = quantity,
            unitPrice = unitPrice,
            subtotal = subtotal,
            refundStatus = refundStatus,
            merchantRemark = merchantRemark,
            reviewedBy = reviewedBy,
            reviewedAt = reviewedAt,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}

/**
 * 退款商品状态枚举
 */
enum class RefundItemStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待处理"),
    APPROVED("APPROVED", "已批准"),
    REJECTED("REJECTED", "已拒绝"),
    REFUNDED("REFUNDED", "已退款");

    companion object {
        fun fromValue(value: String): RefundItemStatus {
            return entries.find { it.value == value } ?: PENDING
        }
    }
}
