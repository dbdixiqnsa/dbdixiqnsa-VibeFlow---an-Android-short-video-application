package com.tiktok.mall.dto

import com.tiktok.mall.entity.UserCoupon
import com.tiktok.mall.entity.UserCouponStatus
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * 用户优惠券DTO
 */
data class UserCouponDTO(
    val id: Long,
    val couponId: Long,
    val couponName: String,
    val couponType: String,
    val thresholdAmount: BigDecimal,
    val discountValue: BigDecimal,
    val maxDiscountAmount: BigDecimal?,
    val status: UserCouponStatus,
    val receivedAt: LocalDateTime,
    val expireAt: LocalDateTime?,
    val isPermanent: Boolean = false,
    val isExpired: Boolean = if (isPermanent || expireAt == null) false else LocalDateTime.now().isAfter(expireAt),
    val isUsable: Boolean = false  // 当前是否可以使用（基于门槛金额判断）
) {
    companion object {
        fun fromEntity(userCoupon: UserCoupon, couponDTO: CouponDTO? = null): UserCouponDTO {
            return UserCouponDTO(
                id = userCoupon.id,
                couponId = userCoupon.couponId,
                couponName = couponDTO?.name ?: "",
                couponType = couponDTO?.type?.name ?: "",
                thresholdAmount = couponDTO?.thresholdAmount ?: BigDecimal.ZERO,
                discountValue = couponDTO?.discountValue ?: BigDecimal.ZERO,
                maxDiscountAmount = couponDTO?.maxDiscountAmount,
                status = userCoupon.status,
                receivedAt = userCoupon.receivedAt,
                expireAt = userCoupon.expireAt,
                isPermanent = userCoupon.isPermanent
            )
        }

        fun fromEntityWithCoupon(userCoupon: UserCoupon, couponName: String, couponType: String,
                                  thresholdAmount: BigDecimal, discountValue: BigDecimal,
                                  maxDiscountAmount: BigDecimal?): UserCouponDTO {
            return UserCouponDTO(
                id = userCoupon.id,
                couponId = userCoupon.couponId,
                couponName = couponName,
                couponType = couponType,
                thresholdAmount = thresholdAmount,
                discountValue = discountValue,
                maxDiscountAmount = maxDiscountAmount,
                status = userCoupon.status,
                receivedAt = userCoupon.receivedAt,
                expireAt = userCoupon.expireAt,
                isPermanent = userCoupon.isPermanent
            )
        }
    }

    // 获取优惠描述文本
    fun getDiscountDesc(): String {
        return when (couponType) {
            "FULL_REDUCE" -> "减${discountValue.setScale(0)}元"
            "DISCOUNT" -> {
                val discountPercent = discountValue.multiply(BigDecimal(10))
                if (maxDiscountAmount != null) {
                    "打${discountPercent}折(最高减${maxDiscountAmount.setScale(0)}元)"
                } else {
                    "打${discountPercent}折"
                }
            }
            else -> ""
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
