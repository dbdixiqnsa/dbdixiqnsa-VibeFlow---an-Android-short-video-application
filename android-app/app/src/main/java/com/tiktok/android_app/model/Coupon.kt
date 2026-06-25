package com.tiktok.android_app.model

/**
 * 优惠券数据模型
 */
data class Coupon(
    val id: Long,
    val name: String,
    val type: String,  // FULL_REDUCE / DISCOUNT
    val typeDesc: String?,
    val thresholdAmount: Double,
    val discountValue: Double,
    val maxDiscountAmount: Double?,
    val totalCount: Int?,
    val claimedCount: Int,
    val remainingCount: Int?,
    val startTime: String?,
    val endTime: String?,
    val description: String?,
    val status: Int,
    val statusDesc: String?,
    val isNewUserOnly: Boolean,
    val discountDesc: String?,
    val canClaim: Boolean = true,
    val isPermanent: Boolean = false  // 是否永久有效
) {
    /**
     * 是否是满减券
     */
    fun isFullReduce(): Boolean = type == "FULL_REDUCE"

    /**
     * 是否是折扣券
     */
    fun isDiscount(): Boolean = type == "DISCOUNT"

    /**
     * 获取优惠金额描述
     */
    fun getDiscountText(): String {
        return if (isFullReduce()) {
            "减${discountValue.toInt()}元"
        } else {
            "打${discountValue * 10}折"
        }
    }

    /**
     * 获取门槛描述
     */
    fun getThresholdText(): String {
        return if (thresholdAmount > 0) {
            "满${thresholdAmount.toInt()}元可用"
        } else {
            "无门槛"
        }
    }

    /**
     * 获取最大折扣金额描述（仅折扣券有此字段）
     */
    fun getMaxDiscountText(): String? {
        return maxDiscountAmount?.let { maxAmount ->
            if (maxAmount > 0) {
                "最高抵${maxAmount.toInt()}元"
            } else null
        }
    }
}

/**
 * 用户优惠券数据模型
 */
data class UserCoupon(
    val id: Long,
    val couponId: Long,
    val couponName: String,
    val couponType: String,
    val thresholdAmount: Double,
    val discountValue: Double,
    val maxDiscountAmount: Double?,
    val status: String,  // UNUSED / USED / EXPIRED
    val receivedAt: String?,
    val expireAt: String?,
    val isPermanent: Boolean = false,
    val isExpired: Boolean = false,
    val isUsable: Boolean = false
) {
    /**
     * 是否已使用
     */
    fun isUsed(): Boolean = status == "USED"

    /**
     * 是否未使用
     */
    fun isUnused(): Boolean = status == "UNUSED"

    /**
     * 是否已过期
     */
    fun isCouponExpired(): Boolean = status == "EXPIRED" || isExpired

    /**
     * 获取优惠金额描述
     */
    fun getDiscountText(): String {
        return if (couponType == "FULL_REDUCE") {
            "减${discountValue.toInt()}元"
        } else {
            "打${discountValue * 10}折"
        }
    }

    /**
     * 获取门槛描述
     */
    fun getThresholdText(): String {
        return if (thresholdAmount > 0) {
            "满${thresholdAmount.toInt()}元可用"
        } else {
            "无门槛"
        }
    }

    /**
     * 获取最大折扣金额描述（仅折扣券有此字段）
     */
    fun getMaxDiscountText(): String? {
        return maxDiscountAmount?.let { maxAmount ->
            if (maxAmount > 0) {
                "最高抵${maxAmount.toInt()}元"
            } else null
        }
    }
}
