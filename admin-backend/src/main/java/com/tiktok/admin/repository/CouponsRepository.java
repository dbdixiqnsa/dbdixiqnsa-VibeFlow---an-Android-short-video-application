package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Coupons;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 优惠券Repository
 */
@Repository
public interface CouponsRepository extends JpaRepository<Coupons, Long>, JpaSpecificationExecutor<Coupons> {

    /**
     * 根据名称模糊搜索
     */
    List<Coupons> findByNameContainingIgnoreCase(String name);

    /**
     * 根据类型查询
     */
    List<Coupons> findByType(Coupons.CouponType type);

    /**
     * 根据状态查询
     */
    List<Coupons> findByStatus(Integer status);

    /**
     * 统计已领取数量
     */
    @Query("SELECT SUM(c.claimedCount) FROM Coupons c WHERE c.id = :couponId")
    Long sumClaimedCount(@Param("couponId") Long couponId);

    /**
     * 更新优惠券状态
     */
    @Modifying
    @Query("UPDATE Coupons c SET c.status = :status WHERE c.id = :id")
    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    /**
     * 删除优惠券（设置为下架状态）
     */
    @Modifying
    @Query("UPDATE Coupons c SET c.status = 0 WHERE c.id = :id")
    int deactivateCoupon(@Param("id") Long id);

    /**
     * 统计已使用的优惠券数量
     */
    @Query("SELECT COUNT(uc) FROM UserCoupons uc WHERE uc.couponId = :couponId AND uc.status = 'USED'")
    Long countUsedCoupons(@Param("couponId") Long couponId);
}
