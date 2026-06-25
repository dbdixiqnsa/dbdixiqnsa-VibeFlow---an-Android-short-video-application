package com.tiktok.mall.dto

import com.tiktok.mall.entity.Coupon
import com.tiktok.mall.entity.CouponType
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * 优惠券DTO
 */
data class CouponDTO(
    val id: Long,
    val name: String,
    val type: CouponType,
    val thresholdAmount: BigDecimal,
    val discountValue: BigDecimal,
    val maxDiscountAmount: BigDecimal?,
    val totalCount: Int?,
    val claimedCount: Int,
    val remainingCount: Int?,
    val startTime: LocalDateTime?,
    val endTime: LocalDateTime?,
    val description: String?,
    val status: Int,
    val isNewUserOnly: Boolean,
    val isPermanent: Boolean,
    val canClaim: Boolean = true  // 是否可以领取
) {
    companion object {
        fun fromEntity(coupon: Coupon): CouponDTO {
            val remaining = coupon.totalCount?.let { it - coupon.claimedCount }
            val now = LocalDateTime.now()
            val canClaim = coupon.status == 1 &&
                    (coupon.startTime == null || now.isAfter(coupon.startTime)) &&
                    (coupon.isPermanent || coupon.endTime == null || now.isBefore(coupon.endTime)) &&
                    (coupon.totalCount == null || remaining!! > 0)

            return CouponDTO(
                id = coupon.id,
                name = coupon.name,
                type = coupon.type,
                thresholdAmount = coupon.thresholdAmount,
                discountValue = coupon.discountValue,
                maxDiscountAmount = coupon.maxDiscountAmount,
                totalCount = coupon.totalCount,
                claimedCount = coupon.claimedCount,
                remainingCount = remaining,
                startTime = coupon.startTime,
                endTime = coupon.endTime,
                description = coupon.description,
                status = coupon.status,
                isNewUserOnly = coupon.isNewUserOnly,
                isPermanent = coupon.isPermanent,
                canClaim = canClaim
            )
        }
    }

    // 获取优惠描述文本
    fun getDiscountDesc(): String {
        return when (type) {
            CouponType.FULL_REDUCE -> "减${discountValue.setScale(0)}元"
            CouponType.DISCOUNT -> {
                val discountPercent = discountValue.multiply(BigDecimal(10))
                if (maxDiscountAmount != null) {
                    "打${discountPercent}折(最高减${maxDiscountAmount.setScale(0)}元)"
                } else {
                    "打${discountPercent}折"
                }
            }
        }
    }

    // 获取门槛描述
    fun getThresholdDesc(): String {
        return if (thresholdAmount > BigDecimal.ZERO) {
            "满${thresholdAmount.setScale(0)}元可用"
        } else {
            "无门槛"
        }
    }
}
