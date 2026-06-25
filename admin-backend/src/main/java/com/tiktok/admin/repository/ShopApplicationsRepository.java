package com.tiktok.admin.repository;

import com.tiktok.admin.entity.ShopApplications;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * 开店申请主表 Repository
 */
@Repository
public interface ShopApplicationsRepository extends JpaRepository<ShopApplications, Long>, JpaSpecificationExecutor<ShopApplications> {

    /**
     * 根据状态统计申请数量
     */
    long countByStatus(String status);
}