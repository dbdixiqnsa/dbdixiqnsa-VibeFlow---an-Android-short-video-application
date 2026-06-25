package com.tiktok.mall.repository

import com.tiktok.mall.entity.Coupon
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

/**
 * 优惠券仓库
 */
@Repository
interface CouponRepository : JpaRepository<Coupon, Long> {

    // 查询上架且在有效期内的优惠券
    fun findByStatusAndStartTimeLessThanEqualAndEndTimeGreaterThanEqual(
        status: Int,
        now1: LocalDateTime,
        now2: LocalDateTime
    ): List<Coupon>

    // 查询上架且已开始但未过期的优惠券（包含永久优惠券）
    fun findByStatusAndStartTimeLessThanEqual(status: Int, now: LocalDateTime): List<Coupon>

    // 查询指定优惠券（用于验证）
    fun findByIdAndStatus(id: Long, status: Int): Coupon?

    // 原子递增已领取数量
    @Modifying
    @Query("UPDATE Coupon c SET c.claimedCount = c.claimedCount + 1 WHERE c.id = :id")
    fun incrementClaimedCount(@Param("id") id: Long): Int

    // 原子递减已领取数量（用于回滚）
    @Modifying
    @Query("UPDATE Coupon c SET c.claimedCount = c.claimedCount - 1 WHERE c.id = :id AND c.claimedCount > 0")
    fun decrementClaimedCount(@Param("id") id: Long): Int

    // 根据名称模糊搜索
    fun findByNameContainingIgnoreCase(name: String): List<Coupon>

    // 查询所有上架的优惠券（包含永久优惠券，不限制有效期）
    fun findByStatus(status: Int): List<Coupon>
}
