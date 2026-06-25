package com.tiktok.android_app.model

import com.google.gson.annotations.SerializedName

/**
 * 退款申请数据模型（支持多商品退款）
 */
data class RefundRequest(
    val id: Long,
    val orderId: Long,
    val orderNo: String? = null,
    val userId: Long,
    val amount: String,
    val reason: String? = null,
    val status: String,
    val rejectReason: String? = null,
    val reviewedBy: Long? = null,
    val reviewedAt: String? = null,
    val processedAt: String? = null,
    val createdAt: String,
    val updatedAt: String? = null,
    // 退款范围：FULL=整单退款, PARTIAL=部分退款
    val refundScope: String = "PARTIAL",
    // 商家处理相关字段（整体）
    val needReturn: Int = 1,  // 是否需要退货: 0=不需要, 1=需要（统一退货退款）
    val returnStatus: String? = null,  // 退货状态: PENDING, RETURNED, RECEIVED, REJECTED
    val returnAddress: String? = null,  // 退货地址
    val returnLogistics: String? = null,  // 退货物流公司
    val returnTrackingNumber: String? = null,  // 退货物流单号
    val merchantRemark: String? = null,  // 商家备注
    // 自动同意相关字段
    val deadline: String? = null,  // 商家处理截止时间
    val autoApproved: Int = 0,  // 是否自动同意: 0=否, 1=是
    val autoApprovedAt: String? = null,  // 自动同意时间
    // 退款商品明细列表
    val items: List<RefundItem>? = null
) {
    /**
     * 获取退款状态显示名称
     */
    fun getStatusDisplayName(): String {
        return when (status.uppercase()) {
            "PENDING" -> "待审批"
            "PROCESSING" -> "处理中"
            "AUTO_APPROVED" -> "自动同意"
            "APPROVED" -> "已同意"
            "REJECTED" -> "已拒绝"
            "COMPLETED" -> "已完成"
            "CANCELLED" -> "已取消"
            else -> status
        }
    }

    /**
     * 获取退货状态显示名称
     */
    fun getReturnStatusDisplayName(): String {
        return when (returnStatus?.uppercase()) {
            "PENDING" -> "待退货"
            "RETURNED" -> "已退货"
            "RECEIVED" -> "商家已收货"
            "REJECTED" -> "退货被拒绝"
            else -> ""
        }
    }

    /**
     * 检查是否需要退货
     */
    fun needsReturn(): Boolean = needReturn == 1

    /**
     * 检查是否处于待审批状态
     */
    fun isPending(): Boolean = status.uppercase() == "PENDING"

    /**
     * 检查是否被拒绝
     */
    fun isRejected(): Boolean = status.uppercase() == "REJECTED"

    /**
     * 检查是否已同意
     */
    fun isApproved(): Boolean = status.uppercase() in listOf("APPROVED", "AUTO_APPROVED")

    /**
     * 检查是否整单退款
     */
    fun isFullRefund(): Boolean = refundScope.uppercase() == "FULL"

    /**
     * 检查是否自动同意
     */
    fun isAutoApproved(): Boolean = autoApproved == 1

    /**
     * 获取可退款商品总数
     */
    fun getItemCount(): Int = items?.size ?: 0
}

/**
 * 退款商品明细
 */
data class RefundItem(
    val id: Long,
    val refundRequestId: Long,
    val orderItemId: Long,
    val storeId: Long,
    val productId: Long,
    val skuId: Long? = null,
    val productTitle: String? = null,
    val skuAttrs: String? = null,
    val quantity: Int,
    val unitPrice: String,
    val subtotal: String,
    val refundStatus: String,  // PENDING, APPROVED, REJECTED, REFUNDED
    val merchantRemark: String? = null,
    val reviewedBy: Long? = null,
    val reviewedAt: String? = null
) {
    /**
     * 获取商品退款状态显示名称
     */
    fun getStatusDisplayName(): String {
        return when (refundStatus.uppercase()) {
            "PENDING" -> "待审批"
            "APPROVED" -> "已同意"
            "REJECTED" -> "已拒绝"
            "REFUNDED" -> "已退款"
            else -> refundStatus
        }
    }

    /**
     * 检查是否已审批
     */
    fun isReviewed(): Boolean = refundStatus.uppercase() in listOf("APPROVED", "REJECTED", "REFUNDED")

    /**
     * 检查是否已同意
     */
    fun isApproved(): Boolean = refundStatus.uppercase() == "APPROVED"
}

/**
 * 退款状态响应
 */
data class RefundStatusResponse(
    val hasRefundRequest: Boolean,
    val refundRequest: RefundRequest? = null,
    val message: String? = null
)

/**
 * 退款申请列表响应
 */
data class RefundListResponse(
    val refundRequests: List<RefundRequest>,
    val total: Int
)

/**
 * 退款申请请求（支持多商品）
 */
data class ApplyRefundRequest(
    val userId: Long,
    val orderId: Long,
    val items: List<RefundItemRequest>,  // 多个商品
    val reason: String,
    val refundScope: String,  // FULL=整单退款, PARTIAL=部分退款
    val amount: String? = null  // 可空，后端自动计算
)

/**
 * 退款商品请求
 */
data class RefundItemRequest(
    val orderItemId: Long,
    val quantity: Int
)

/**
 * 拒绝退款请求
 */
data class RejectRefundRequest(
    val reviewedBy: Long,
    val rejectReason: String
)

/**
 * 商家处理退款请求
 */
data class ProcessRefundRequest(
    val reviewedBy: Long,
    val approved: Boolean,
    val rejectReason: String? = null,
    val merchantRemark: String? = null,
    val needReturn: Int? = null,
    val returnAddress: String? = null,
    val itemIds: List<Long>? = null  // 指定要处理的商品ID列表，null表示处理所有
)
