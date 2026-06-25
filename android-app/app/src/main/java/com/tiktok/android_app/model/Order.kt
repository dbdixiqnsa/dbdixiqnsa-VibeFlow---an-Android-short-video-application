package com.tiktok.android_app.model

import java.text.SimpleDateFormat
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * 订单数据模型（支持多商家合并订单）
 */
data class Order(
    val id: Long,
    val orderNo: String,
    val userId: Long,
    val totalAmount: String,
    val paidAmount: String,
    val status: String,
    val displayStatus: String? = null,  // 计算后的显示状态（后端返回）
    val originalStatus: String? = null,  // 原始状态（后端返回）
    val paymentMethod: String?,
    val shippingAddressId: Long?,
    val remark: String?,
    val shippingFee: String,
    val shippingRecipient: String?,
    val shippingPhone: String?,
    val shippingAddressText: String?,
    val storeId: Long?,  // 保留用于单店铺订单兼容
    val storeName: String?,
    val couponId: Long? = null,  // 优惠券ID
    val couponDiscount: String? = null,  // 优惠券优惠金额
    val expireAt: String?,
    val alipayTradeNo: String?,
    val orderType: String = "NORMAL",  // 订单类型: NORMAL=普通单店铺订单, MERGE=合并多店铺订单
    val createdAt: String,
    val updatedAt: String,
    val items: List<OrderItem>? = null,
    val merchants: List<OrderMerchant>? = null  // 多商家订单时包含多个商家信息
) {
    /**
     * 检查订单是否过期（待支付状态）
     * @return 过期时间戳（毫秒），如果未过期返回剩余毫秒数，已过期或不是待支付返回 -1
     */
    fun getExpireTimeMillis(): Long {
        if (status != "PENDING") return -1

        val expireStr = expireAt ?: return -1
        return try {
            if (expireStr.length >= 19) {
                val expireFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss")
                expireFormat.timeZone = TimeZone.getTimeZone("UTC")
                val expireDate = expireFormat.parse(expireStr.substring(0, 19))
                expireDate?.time ?: -1
            } else {
                -1
            }
        } catch (_: Exception) {
            -1
        }
    }

    /**
     * 获取剩余时间（毫秒）
     */
    fun getRemainingMillis(): Long {
        val expireMillis = getExpireTimeMillis()
        if (expireMillis <= 0) return -1
        val now = System.currentTimeMillis()
        return expireMillis - now
    }

    /**
     * 是否显示倒计时（待支付且未过期）
     */
    fun shouldShowCountdown(): Boolean {
        return status == "PENDING" && getRemainingMillis() > 0
    }

    /**
     * 格式化剩余时间为 MM:ss 或 HH:mm:ss
     */
    fun formatRemainingTime(): String {
        val remaining = getRemainingMillis()
        if (remaining <= 0) return "00:00"

        val hours = TimeUnit.MILLISECONDS.toHours(remaining)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(remaining) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(remaining) % 60

        return if (hours > 0) {
            String.format("%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    /**
     * 获取过期时间（格式化字符串）
     */
    fun getExpireTimeFormatted(): String {
        val expireStr = expireAt ?: return ""
        return try {
            if (expireStr.length >= 19) {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss")
                inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                val date = inputFormat.parse(expireStr.substring(0, 19))

                val outputFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                outputFormat.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
                date?.let { outputFormat.format(it) } ?: expireStr
            } else {
                expireStr
            }
        } catch (_: Exception) {
            expireStr
        }
    }
}

/**
 * 订单项数据模型（支持按商品发货和退款）
 */
data class OrderItem(
    val id: Long,
    val orderId: Long,
    val skuId: Long?,
    val productId: Long,
    val storeId: Long?,  // 店铺ID，支持多商家订单
    val productTitle: String?,  // 商品标题快照
    val productImage: String?,  // 商品图片快照
    val skuAttrs: String?,  // SKU属性快照
    val quantity: Int,
    val unitPrice: String,
    val totalPrice: String,
    // 发货状态
    val shippingStatus: String = "PENDING",  // PENDING=待发货, PREPARING=准备中, SHIPPED=已发货, DELIVERED=已送达, RECEIVED=已收货
    val shippedAt: String?,  // 发货时间
    val deliveredAt: String?,  // 收货时间
    // 是否已评价
    val reviewed: Boolean = false,  // false=未评价, true=已评价
    val reviewId: Long? = null,  // 评价ID
    // 物流信息
    val trackingCompany: String?,  // 物流公司
    val trackingNumber: String?,  // 物流单号
    val logisticsInfo: String?,  // 完整物流信息（JSON）
    // 退款状态
    val refundStatus: String = "NONE",  // NONE=无退款, REQUESTED=已申请退款, APPROVED=已批准, REJECTED=已拒绝, REFUNDED=已退款
    val refundRequestId: Long?,  // 关联退款申请ID
    // 兼容旧字段（用于API兼容）
    val productName: String? = null,
    val productImageUrl: String? = null,
    val storeName: String? = null,
    val createdAt: String
)

/**
 * 订单-商家关联模型（多商家订单使用）
 */
data class OrderMerchant(
    val id: Long,
    val orderId: Long,
    val storeId: Long,
    val storeName: String?,
    val subtotal: String,  // 该商家商品小计金额
    val shippingFee: String,  // 该商家承担的运费
    val status: String,  // 该商家订单状态: PENDING, PROCESSING, SHIPPED, COMPLETED, REFUNDED
    val refundStatus: String = "NONE",  // NONE=无退款, PARTIAL=部分退款, FULL=全额退款
    val totalRefundAmount: String = "0.00",  // 已退款总金额
    val pendingRefundAmount: String = "0.00",  // 待退款金额
    val merchantRemark: String?,
    val createdAt: String,
    val updatedAt: String
)

/**
 * 发货记录模型
 */
data class Shipment(
    val id: Long,
    val orderId: Long,
    val orderItemId: Long,
    val storeId: Long,
    val storeName: String?,
    val shippingStatus: String,  // PENDING, PREPARING, SHIPPED, DELIVERED, CANCELLED
    val trackingCompany: String?,
    val trackingNumber: String?,
    val logisticsInfo: String?,
    // 发货地址快照
    val shipperName: String?,
    val shipperPhone: String?,
    val shipperAddress: String?,
    // 收货地址快照
    val recipientName: String?,
    val recipientPhone: String?,
    val recipientAddress: String?,
    val recipientPostalCode: String?,
    // 费用
    val shippingFee: String?,
    val estimatedDelivery: String?,
    val actualDelivery: String?,
    // 备注
    val remark: String?,
    val createdAt: String,
    val updatedAt: String
)

/**
 * 订单状态枚举
 */
enum class OrderStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待支付"),
    PENDING_SHIPPED("PENDING_SHIPPED", "待发货"),
    SHIPPED("SHIPPED", "已发货"),
    DELIVERED("DELIVERED", "已送达"),
    COMPLETED("COMPLETED", "已完成"),
    CANCELLED("CANCELLED", "已取消"),
    REFUNDED("REFUNDED", "已退款"),
    REFUND_PENDING("REFUND_PENDING", "退款中"),
    REFUND_REJECTED("REFUND_REJECTED", "拒绝退款"),  // 全部拒绝退款
    PARTIAL_REFUND_COMPLETED("PARTIAL_REFUND_COMPLETED", "退款完成(部分成功)"),  // 部分同意部分拒绝
    EXPIRED("EXPIRED", "已过期");

    companion object {
        fun fromValue(value: String): OrderStatus {
            return entries.find { it.value == value } ?: PENDING
        }
    }
}

/**
 * 发货状态枚举
 */
enum class ShippingStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待发货"),
    PREPARING("PREPARING", "准备中"),
    SHIPPED("SHIPPED", "已发货"),
    DELIVERED("DELIVERED", "已送达"),
    RECEIVED("RECEIVED", "已收货");

    companion object {
        fun fromValue(value: String): ShippingStatus {
            return entries.find { it.value == value } ?: PENDING
        }
    }
}

/**
 * 退款状态枚举
 */
enum class RefundStatus(val value: String, val displayName: String) {
    NONE("NONE", "无退款"),
    REQUESTED("REQUESTED", "退款申请中"),
    APPROVED("APPROVED", "已批准"),
    REJECTED("REJECTED", "已拒绝"),
    REFUNDED("REFUNDED", "已退款");

    companion object {
        fun fromValue(value: String): RefundStatus {
            return entries.find { it.value == value } ?: NONE
        }
    }
}

/**
 * 订单类型枚举
 */
enum class OrderType(val value: String, val displayName: String) {
    NORMAL("NORMAL", "普通订单"),
    MERGE("MERGE", "合并订单");

    companion object {
        fun fromValue(value: String): OrderType {
            return entries.find { it.value == value } ?: NORMAL
        }
    }
}

/**
 * 订单列表响应
 */
data class OrderListResponse(
    val orders: List<Order>,
    val total: Int,
    val page: Int,
    val pageSize: Int
)

/**
 * 订单详情响应
 */
data class OrderDetailResponse(
    val order: Order,
    val items: List<OrderItem>,
    val payment: Payment?
)

/**
 * 支付记录
 */
data class Payment(
    val id: Long,
    val orderId: Long,
    val amount: String,
    val status: String,
    val provider: String,
    val providerTradeNo: String?,
    val createdAt: String,
    val updatedAt: String
)
