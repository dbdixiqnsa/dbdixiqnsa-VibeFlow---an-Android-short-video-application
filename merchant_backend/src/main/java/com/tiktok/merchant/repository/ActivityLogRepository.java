package com.tiktok.merchant.repository;

import com.tiktok.merchant.entity.ActivityLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    /**
     * 查询用户的最近活动（按时间倒序）
     */
    Page<ActivityLog> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    /**
     * 查询店铺相关的活动（按时间倒序）
     */
    Page<ActivityLog> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    /**
     * 查询用户在指定时间范围内的活动
     */
    @Query("SELECT a FROM ActivityLog a WHERE a.userId = :userId AND a.createdAt BETWEEN :startTime AND :endTime ORDER BY a.createdAt DESC")
    List<ActivityLog> findByUserIdAndTimeRange(
        @Param("userId") Long userId,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * 统计用户某种操作类型的数量
     */
    long countByUserIdAndActionType(Long userId, String actionType);

    /**
     * 统计店铺某种操作类型的数量
     */
    long countByStoreIdAndActionType(Long storeId, String actionType);
}