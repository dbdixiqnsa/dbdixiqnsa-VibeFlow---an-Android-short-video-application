package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Orders;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * 订单表 Repository
 */
@Repository
public interface OrdersRepository extends JpaRepository<Orders, Long> {

    /**
     * 统计指定时间范围内的订单数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 根据状态统计订单数
     */
    long countByStatus(String status);

    /**
     * 统计总订单数
     */
    long count();
}