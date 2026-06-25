package com.tiktok.mall.dto

import javax.validation.constraints.Min
import javax.validation.constraints.NotNull

/**
 * 领取优惠券请求
 */
data class ClaimCouponRequest(
    @field:NotNull(message = "优惠券ID不能为空")
    val couponId: Long
)
