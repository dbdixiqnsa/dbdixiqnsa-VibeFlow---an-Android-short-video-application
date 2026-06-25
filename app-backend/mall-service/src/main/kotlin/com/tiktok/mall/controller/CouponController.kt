package com.tiktok.mall.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.common.util.JwtUtils
import com.tiktok.mall.dto.*
import com.tiktok.mall.service.CouponService
import org.springframework.web.bind.annotation.*
import java.math.BigDecimal
import javax.servlet.http.HttpServletRequest
import javax.validation.Valid

@RestController
@RequestMapping(value = ["/mall/coupons", "/api/v1/mall/coupons"])
class CouponController(
    private val couponService: CouponService,
    private val jwtUtils: JwtUtils
) {

    @GetMapping("/my")
    fun getMyCoupons(
        @RequestParam(required = false) status: String?,
        httpRequest: HttpServletRequest
    ): ApiResponse<List<UserCouponDTO>> {
        val userId = getUserIdFromRequest(httpRequest)
            ?: return ApiResponse.unauthorized<List<UserCouponDTO>>("请先登录")
        return ApiResponse.success(couponService.getUserCoupons(userId, status))
    }

    @GetMapping("/available")
    fun getAvailableCoupons(
        @RequestParam(required = false) orderAmount: BigDecimal?,
        httpRequest: HttpServletRequest
    ): ApiResponse<List<UserCouponDTO>> {
        val userId = getUserIdFromRequest(httpRequest)
            ?: return ApiResponse.unauthorized<List<UserCouponDTO>>("请先登录")
        return ApiResponse.success(couponService.getAvailableCoupons(userId, orderAmount))
    }

    @PostMapping("/claim")
    fun claimCoupon(
        @Valid @RequestBody request: ClaimCouponRequest,
        httpRequest: HttpServletRequest
    ): ApiResponse<String> {
        val userId = getUserIdFromRequest(httpRequest)
            ?: return ApiResponse.unauthorized<String>("请先登录")

        val result = couponService.claimCoupon(userId, request.couponId)
        return if (result.isSuccess) {
            ApiResponse.success<String>(result.getOrNull() ?: "领取成功")
        } else {
            ApiResponse.error<String>(400, result.exceptionOrNull()?.message ?: "领取失败")
        }
    }

    @GetMapping("/claimable")
    fun getClaimableCoupons(httpRequest: HttpServletRequest): ApiResponse<List<CouponDTO>> {
        val userId = getUserIdFromRequest(httpRequest)
            ?: return ApiResponse.unauthorized<List<CouponDTO>>("请先登录")
        return ApiResponse.success(couponService.getAvailableCouponsForClaim(userId))
    }

    @PostMapping("/calculate")
    fun calculateDiscount(
        @RequestBody request: Map<String, Any>,
        httpRequest: HttpServletRequest
    ): ApiResponse<DiscountResult> {
        val userId = getUserIdFromRequest(httpRequest)
            ?: return ApiResponse.unauthorized<DiscountResult>("请先登录")

        val couponId = (request["couponId"] as? Number)?.toLong()
            ?: return ApiResponse.badRequest<DiscountResult>("优惠券ID不能为空")
        val orderAmount = (request["orderAmount"] as? Number)?.let { BigDecimal(it.toString()) }
            ?: return ApiResponse.badRequest<DiscountResult>("订单金额不能为空")

        val result = couponService.calculateDiscount(couponId, orderAmount)
            ?: return ApiResponse.notFound<DiscountResult>("优惠券不存在")

        return ApiResponse.success(result)
    }

    @PostMapping("/use")
    fun useCoupon(
        @RequestBody request: Map<String, Any>,
        httpRequest: HttpServletRequest
    ): ApiResponse<DiscountResult> {
        val userId = getUserIdFromRequest(httpRequest)
            ?: return ApiResponse.unauthorized<DiscountResult>("请先登录")

        val userCouponId = (request["userCouponId"] as? Number)?.toLong()
            ?: return ApiResponse.badRequest<DiscountResult>("用户优惠券ID不能为空")
        val orderId = (request["orderId"] as? Number)?.toLong()
            ?: return ApiResponse.badRequest<DiscountResult>("订单ID不能为空")

        // 冻结优惠券（创建订单时预留，支付成功后再确认使用）
        val result = couponService.freezeCoupon(userCouponId, orderId)
        return if (result.isSuccess) {
            ApiResponse.success(result.getOrNull())
        } else {
            ApiResponse.error<DiscountResult>(400, result.exceptionOrNull()?.message ?: "冻结失败")
        }
    }

    @GetMapping("/new-user")
    fun getNewUserCoupon(httpRequest: HttpServletRequest): ApiResponse<Map<String, Any?>> {
        val userId = getUserIdFromRequest(httpRequest)
            ?: return ApiResponse.unauthorized<Map<String, Any?>>("请先登录")

        val coupon = couponService.getNewUserCoupon()
        val hasReceived = couponService.hasReceivedNewUserCoupon(userId)

        val responseData: Map<String, Any?> = if (coupon != null && !hasReceived) {
            mapOf("coupon" to coupon, "hasReceived" to false)
        } else {
            mapOf("coupon" to null, "hasReceived" to hasReceived)
        }
        return ApiResponse.success(responseData)
    }

    private fun getUserIdFromRequest(httpRequest: HttpServletRequest): Long? {
        val authHeader = httpRequest.getHeader("Authorization")
            ?: httpRequest.getHeader("authorization")
        if (authHeader.isNullOrEmpty()) return null

        val token = if (authHeader.startsWith("Bearer ")) authHeader.substring(7) else authHeader
        return try {
            if (jwtUtils.validateToken(token)) jwtUtils.getUserIdFromToken(token) else null
        } catch (e: Exception) { null }
    }
}
