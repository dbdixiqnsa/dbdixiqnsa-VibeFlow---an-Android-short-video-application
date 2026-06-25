package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Stores;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 店铺表 Repository
 */
@Repository
public interface StoresRepository extends JpaRepository<Stores, Long>, JpaSpecificationExecutor<Stores> {

    /**
     * 根据申请ID查找店铺
     */
    Optional<Stores> findByApplicationId(Long applicationId);

    /**
     * 根据用户ID查找店铺
     */
    Optional<Stores> findByUserId(Long userId);

    /**
     * 根据用户ID和状态查找店铺
     */
    Optional<Stores> findByUserIdAndStatus(Long userId, Stores.Status status);

    /**
     * 根据状态统计店铺数量
     */
    long countByStatus(Stores.Status status);

    /**
     * 统计指定时间范围内创建的店铺数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 统计创建时间之后的店铺数
     */
    long countByCreatedAtAfter(LocalDateTime dateTime);
}