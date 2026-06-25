package com.tiktok.mall.repository

import com.tiktok.mall.entity.UserCoupon
import com.tiktok.mall.entity.UserCouponStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

/**
 * 用户优惠券仓库
 */
@Repository
interface UserCouponRepository : JpaRepository<UserCoupon, Long> {

    fun findByUserIdAndCouponId(userId: Long, couponId: Long): UserCoupon?

    fun findByUserIdOrderByReceivedAtDesc(userId: Long): List<UserCoupon>

    fun findByUserIdAndStatusOrderByReceivedAtDesc(userId: Long, status: UserCouponStatus): List<UserCoupon>

    @Query("SELECT uc FROM UserCoupon uc WHERE uc.userId = :userId AND uc.status = 'UNUSED' AND (uc.isPermanent = true OR uc.expireAt > :now)")
    fun findAvailableCouponsByUserId(@Param("userId") userId: Long, @Param("now") now: LocalDateTime): List<UserCoupon>

    fun countByUserId(userId: Long): Long

    fun findByUsedOrderId(orderId: Long): UserCoupon?

    @Modifying
    @Query("UPDATE UserCoupon uc SET uc.status = 'USED', uc.usedAt = :usedAt, uc.usedOrderId = :orderId WHERE uc.id = :id AND uc.status = 'UNUSED'")
    fun markAsUsed(@Param("id") id: Long, @Param("orderId") orderId: Long, @Param("usedAt") usedAt: LocalDateTime): Int

    @Modifying(clearAutomatically = true)
    @Query("UPDATE UserCoupon uc SET uc.status = 'FROZEN', uc.usedOrderId = :orderId WHERE uc.id = :id AND uc.status = 'UNUSED'")
    fun freezeById(@Param("id") id: Long, @Param("orderId") orderId: Long): Int

    @Modifying(clearAutomatically = true)
    @Query("UPDATE UserCoupon uc SET uc.status = 'UNUSED', uc.usedAt = null, uc.usedOrderId = null WHERE uc.usedOrderId = :orderId AND uc.status = 'FROZEN'")
    fun unfreezeByOrderId(@Param("orderId") orderId: Long): Int

    @Modifying(clearAutomatically = true)
    @Query("UPDATE UserCoupon uc SET uc.status = 'USED', uc.usedAt = :usedAt WHERE uc.usedOrderId = :orderId AND uc.status = 'FROZEN'")
    fun confirmUsedByOrderId(@Param("orderId") orderId: Long, @Param("usedAt") usedAt: LocalDateTime): Int

    @Modifying(clearAutomatically = true)
    @Query("UPDATE UserCoupon uc SET uc.status = 'EXPIRED' WHERE uc.status = 'UNUSED' AND uc.isPermanent = false AND uc.expireAt <= :now")
    fun expireCoupons(@Param("now") now: LocalDateTime): Int
}
