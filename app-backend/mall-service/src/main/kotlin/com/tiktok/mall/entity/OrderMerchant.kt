package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 订单-商家关联实体（支持多店铺订单）
 * 用于记录一个订单涉及的所有商家，每个商家独立结算
 */
@Entity
@Table(name = "order_merchants")
class OrderMerchant() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "order_id", nullable = false)
    var orderId: Long = 0

    @Column(name = "store_id", nullable = false)
    var storeId: Long = 0

    @Column(name = "subtotal", precision = 12, scale = 2, nullable = false)
    var subtotal: BigDecimal = BigDecimal.ZERO

    @Column(name = "shipping_fee", precision = 10, scale = 2)
    var shippingFee: BigDecimal = BigDecimal.ZERO

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: OrderMerchantStatus = OrderMerchantStatus.PENDING

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status", nullable = false)
    var refundStatus: MerchantRefundStatus = MerchantRefundStatus.NONE

    // 已退款总金额
    @Column(name = "total_refund_amount", precision = 12, scale = 2)
    var totalRefundAmount: BigDecimal = BigDecimal.ZERO

    // 待退款金额
    @Column(name = "pending_refund_amount", precision = 12, scale = 2)
    var pendingRefundAmount: BigDecimal = BigDecimal.ZERO

    @Column(name = "merchant_remark", columnDefinition = "TEXT")
    var merchantRemark: String? = null

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        orderId: Long,
        storeId: Long,
        subtotal: BigDecimal = BigDecimal.ZERO,
        shippingFee: BigDecimal = BigDecimal.ZERO,
        status: OrderMerchantStatus = OrderMerchantStatus.PENDING,
        refundStatus: MerchantRefundStatus = MerchantRefundStatus.NONE,
        totalRefundAmount: BigDecimal = BigDecimal.ZERO,
        pendingRefundAmount: BigDecimal = BigDecimal.ZERO,
        merchantRemark: String? = null,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.orderId = orderId
        this.storeId = storeId
        this.subtotal = subtotal
        this.shippingFee = shippingFee
        this.status = status
        this.refundStatus = refundStatus
        this.totalRefundAmount = totalRefundAmount
        this.pendingRefundAmount = pendingRefundAmount
        this.merchantRemark = merchantRemark
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }

    /**
     * 模拟 data class 的 copy 方法
     */
    fun copy(
        id: Long = this.id,
        orderId: Long = this.orderId,
        storeId: Long = this.storeId,
        subtotal: BigDecimal = this.subtotal,
        shippingFee: BigDecimal = this.shippingFee,
        status: OrderMerchantStatus = this.status,
        refundStatus: MerchantRefundStatus = this.refundStatus,
        totalRefundAmount: BigDecimal = this.totalRefundAmount,
        pendingRefundAmount: BigDecimal = this.pendingRefundAmount,
        merchantRemark: String? = this.merchantRemark,
        createdAt: LocalDateTime = this.createdAt,
        updatedAt: LocalDateTime = this.updatedAt
    ): OrderMerchant {
        return OrderMerchant(
            id = id,
            orderId = orderId,
            storeId = storeId,
            subtotal = subtotal,
            shippingFee = shippingFee,
            status = status,
            refundStatus = refundStatus,
            totalRefundAmount = totalRefundAmount,
            pendingRefundAmount = pendingRefundAmount,
            merchantRemark = merchantRemark,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}

/**
 * 订单-商家状态枚举
 */
enum class OrderMerchantStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待处理"),
    PROCESSING("PROCESSING", "处理中"),
    SHIPPED("SHIPPED", "已发货"),
    COMPLETED("COMPLETED", "已完成"),
    REFUNDED("REFUNDED", "已退款");

    companion object {
        fun fromValue(value: String): OrderMerchantStatus {
            return entries.find { it.value == value } ?: PENDING
        }
    }
}

/**
 * 商家退款状态枚举
 */
enum class MerchantRefundStatus(val value: String, val displayName: String) {
    NONE("NONE", "无退款"),
    PARTIAL("PARTIAL", "部分退款"),
    FULL("FULL", "全额退款");

    companion object {
        fun fromValue(value: String): MerchantRefundStatus {
            return entries.find { it.value == value } ?: NONE
        }
    }
}
