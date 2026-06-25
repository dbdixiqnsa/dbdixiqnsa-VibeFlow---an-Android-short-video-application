package com.tiktok.mall.dto

import java.math.BigDecimal

/**
 * 计算优惠结果
 */
data class DiscountResult(
    val couponId: Long,
    val couponName: String,
    val originalAmount: BigDecimal,
    val discountAmount: BigDecimal,
    val finalAmount: BigDecimal,
    val discountDesc: String
)
