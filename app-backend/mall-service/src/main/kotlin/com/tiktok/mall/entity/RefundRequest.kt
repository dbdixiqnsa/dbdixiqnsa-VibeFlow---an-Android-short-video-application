package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 退款申请实体，对应表 `refund_requests`
 * 支持多商品部分退款、多商家独立处理、7天自动同意
 */
@Entity
@Table(name = "refund_requests")
class RefundRequest() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "order_id", nullable = false)
    var orderId: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    // ==================== 退款金额和范围 ====================
    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    var amount: BigDecimal = BigDecimal.ZERO

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_scope", nullable = false)
    var refundScope: RefundScope = RefundScope.PARTIAL

    // ==================== 退款原因 ====================
    @Column(length = 500)
    var reason: String? = null

    // ==================== 状态管理 ====================
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: RefundStatus = RefundStatus.PENDING

    @Column(name = "reject_reason", length = 500)
    var rejectReason: String? = null

    @Column(name = "reviewed_by")
    var reviewedBy: Long? = null

    @Column(name = "reviewed_at")
    var reviewedAt: LocalDateTime? = null

    @Column(name = "processed_at")
    var processedAt: LocalDateTime? = null

    // ==================== 商家处理相关字段（整体） ====================
    @Column(name = "need_return")
    var needReturn: Int = 1  // 默认需要退货退款

    @Enumerated(EnumType.STRING)
    @Column(name = "return_status")
    var returnStatus: ReturnStatus? = null

    @Column(name = "return_address", length = 500)
    var returnAddress: String? = null

    @Column(name = "return_logistics")
    var returnLogistics: String? = null

    @Column(name = "return_tracking_number")
    var returnTrackingNumber: String? = null

    @Column(name = "merchant_remark", length = 500)
    var merchantRemark: String? = null

    // ==================== 自动同意相关字段 ====================
    @Column(name = "deadline")
    var deadline: LocalDateTime? = null  // 商家处理截止时间

    @Column(name = "auto_approved")
    var autoApproved: Int = 0  // 0=否, 1=是

    @Column(name = "auto_approved_at")
    var autoApprovedAt: LocalDateTime? = null

    // ==================== 时间戳 ====================
    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    // ==================== 关联关系 ====================
    @OneToMany(mappedBy = "refundRequest", cascade = [CascadeType.ALL], fetch = FetchType.LAZY)
    var items: MutableList<RefundItem> = mutableListOf()

    /**
     * 全参构造函数
     */
    constructor(
        id: Long = 0,
        orderId: Long,
        userId: Long,
        amount: BigDecimal = BigDecimal.ZERO,
        refundScope: RefundScope = RefundScope.PARTIAL,
        reason: String? = null,
        status: RefundStatus = RefundStatus.PENDING,
        rejectReason: String? = null,
        reviewedBy: Long? = null,
        reviewedAt: LocalDateTime? = null,
        processedAt: LocalDateTime? = null,
        needReturn: Int = 1,
        returnStatus: ReturnStatus? = null,
        returnAddress: String? = null,
        returnLogistics: String? = null,
        returnTrackingNumber: String? = null,
        merchantRemark: String? = null,
        deadline: LocalDateTime? = null,
        autoApproved: Int = 0,
        autoApprovedAt: LocalDateTime? = null,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.orderId = orderId
        this.userId = userId
        this.amount = amount
        this.refundScope = refundScope
        this.reason = reason
        this.status = status
        this.rejectReason = rejectReason
        this.reviewedBy = reviewedBy
        this.reviewedAt = reviewedAt
        this.processedAt = processedAt
        this.needReturn = needReturn
        this.returnStatus = returnStatus
        this.returnAddress = returnAddress
        this.returnLogistics = returnLogistics
        this.returnTrackingNumber = returnTrackingNumber
        this.merchantRemark = merchantRemark
        this.deadline = deadline
        this.autoApproved = autoApproved
        this.autoApprovedAt = autoApprovedAt
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }

    /**
     * 辅助方法：判断是否为整单退款
     */
    fun isFullRefund(): Boolean = refundScope == RefundScope.FULL

    /**
     * 辅助方法：判断是否为部分退款
     */
    fun isPartialRefund(): Boolean = refundScope == RefundScope.PARTIAL

    /**
     * 辅助方法：判断是否自动同意
     */
    fun isAutoApproved(): Boolean = autoApproved == 1

    /**
     * 辅助方法：获取退款商品数量
     */
    fun getItemCount(): Int = items.size

    /**
     * 模拟 data class 的 copy 方法
     */
    fun copy(
        id: Long = this.id,
        orderId: Long = this.orderId,
        userId: Long = this.userId,
        amount: BigDecimal = this.amount,
        refundScope: RefundScope = this.refundScope,
        reason: String? = this.reason,
        status: RefundStatus = this.status,
        rejectReason: String? = this.rejectReason,
        reviewedBy: Long? = this.reviewedBy,
        reviewedAt: LocalDateTime? = this.reviewedAt,
        processedAt: LocalDateTime? = this.processedAt,
        needReturn: Int = this.needReturn,
        returnStatus: ReturnStatus? = this.returnStatus,
        returnAddress: String? = this.returnAddress,
        returnLogistics: String? = this.returnLogistics,
        returnTrackingNumber: String? = this.returnTrackingNumber,
        merchantRemark: String? = this.merchantRemark,
        deadline: LocalDateTime? = this.deadline,
        autoApproved: Int = this.autoApproved,
        autoApprovedAt: LocalDateTime? = this.autoApprovedAt,
        createdAt: LocalDateTime = this.createdAt,
        updatedAt: LocalDateTime = this.updatedAt
    ): RefundRequest {
        return RefundRequest(
            id = id,
            orderId = orderId,
            userId = userId,
            amount = amount,
            refundScope = refundScope,
            reason = reason,
            status = status,
            rejectReason = rejectReason,
            reviewedBy = reviewedBy,
            reviewedAt = reviewedAt,
            processedAt = processedAt,
            needReturn = needReturn,
            returnStatus = returnStatus,
            returnAddress = returnAddress,
            returnLogistics = returnLogistics,
            returnTrackingNumber = returnTrackingNumber,
            merchantRemark = merchantRemark,
            deadline = deadline,
            autoApproved = autoApproved,
            autoApprovedAt = autoApprovedAt,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}

/**
 * 退款范围枚举
 */
enum class RefundScope(val value: String, val displayName: String) {
    FULL("FULL", "整单退款"),
    PARTIAL("PARTIAL", "部分退款");

    companion object {
        fun fromValue(value: String): RefundScope {
            return entries.find { it.value == value } ?: PARTIAL
        }
    }
}

/**
 * 退款状态枚举
 */
enum class RefundStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待处理"),
    PROCESSING("PROCESSING", "处理中"),
    AUTO_APPROVED("AUTO_APPROVED", "自动同意"),
    APPROVED("APPROVED", "已批准"),
    REJECTED("REJECTED", "已拒绝"),
    COMPLETED("COMPLETED", "已完成"),
    CANCELLED("CANCELLED", "已取消"),
    PARTIAL_COMPLETED("PARTIAL_COMPLETED", "部分退款完成");

    companion object {
        fun fromValue(value: String): RefundStatus {
            return entries.find { it.value == value } ?: PENDING
        }
    }
}

/**
 * 退货状态枚举
 */
enum class ReturnStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待退货"),
    RETURNED("RETURNED", "已退货"),
    RECEIVED("RECEIVED", "商家已收货"),
    REJECTED("REJECTED", "退货被拒绝");

    companion object {
        fun fromValue(value: String?): ReturnStatus? {
            if (value == null) return null
            return entries.find { it.value == value }
        }
    }
}
