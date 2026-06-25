package com.tiktok.admin.repository;

import com.tiktok.admin.entity.UserCoupons;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 用户优惠券Repository
 */
@Repository
public interface UserCouponsRepository extends JpaRepository<UserCoupons, Long> {

    /**
     * 查询优惠券的所有领取记录
     */
    Page<UserCoupons> findByCouponId(Long couponId, Pageable pageable);

    /**
     * 查询用户的所有优惠券
     */
    List<UserCoupons> findByUserId(Long userId);

    /**
     * 统计优惠券已领取数量
     */
    long countByCouponId(Long couponId);

    /**
     * 统计优惠券已使用数量
     */
    long countByCouponIdAndStatus(Long couponId, UserCoupons.UserCouponStatus status);

    /**
     * 统计优惠券已过期数量
     */
    long countByCouponIdAndStatusAndExpireAtBefore(Long couponId, UserCoupons.UserCouponStatus status, java.time.LocalDateTime now);

    /**
     * 查询用户是否已领取该优惠券
     */
    boolean existsByUserIdAndCouponId(Long userId, Long couponId);

    /**
     * 分页查询指定优惠券的用户领取记录
     */
    @Query("SELECT uc FROM UserCoupons uc WHERE uc.couponId = :couponId ORDER BY uc.receivedAt DESC")
    Page<UserCoupons> findByCouponIdOrderByReceivedAtDesc(@Param("couponId") Long couponId, Pageable pageable);
}
