package com.tiktok.android_app.network

import com.tiktok.android_app.model.Coupon
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.model.UserCoupon
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * 优惠券API接口
 */
interface CouponApi {

    /**
     * 获取用户的所有优惠券
     * @param status 筛选状态：UNUSED / USED / EXPIRED / ALL（可选）
     */
    @GET("mall/coupons/my")
    fun getMyCoupons(@Query("status") status: String? = null): Call<ApiResponse<List<UserCoupon>>>

    /**
     * 获取用户可用的优惠券（结算页使用）
     * @param orderAmount 订单金额（可选）
     */
    @GET("mall/coupons/available")
    fun getAvailableCoupons(@Query("orderAmount") orderAmount: Double? = null): Call<ApiResponse<List<UserCoupon>>>

    /**
     * 领取优惠券
     */
    @POST("mall/coupons/claim")
    fun claimCoupon(@Body request: ClaimCouponRequest): Call<ApiResponse<String>>

    /**
     * 获取可领取的优惠券列表
     */
    @GET("mall/coupons/claimable")
    fun getClaimableCoupons(): Call<ApiResponse<List<Coupon>>>

    /**
     * 获取新用户优惠券信息
     */
    @GET("mall/coupons/new-user")
    fun getNewUserCoupon(): Call<ApiResponse<Map<String, Any>>>
}

/**
 * 领取优惠券请求
 */
data class ClaimCouponRequest(
    val couponId: Long
)

/**
 * 计算优惠请求
 */
data class CalculateDiscountRequest(
    val couponId: Long,
    val orderAmount: Double
)

/**
 * 计算优惠结果
 */
data class DiscountResult(
    val couponId: Long,
    val couponName: String,
    val originalAmount: Double,
    val discountAmount: Double,
    val finalAmount: Double,
    val discountDesc: String
)
