package com.tiktok.mall.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 用户信息仓库（用于查询新用户状态）
 */
@Repository
interface UserRepository : JpaRepository<com.tiktok.mall.entity.User, Long> {

    // 查询用户是否已领取新用户优惠券
    @Query("SELECT u.hasReceivedNewUserCoupon FROM com.tiktok.mall.entity.User u WHERE u.id = :userId")
    fun hasReceivedNewUserCoupon(@Param("userId") userId: Long): Boolean?

    // 标记用户已领取新用户优惠券
    @Modifying
    @Query("UPDATE com.tiktok.mall.entity.User u SET u.hasReceivedNewUserCoupon = 1 WHERE u.id = :userId")
    fun markNewUserCouponReceived(@Param("userId") userId: Long): Int
}
