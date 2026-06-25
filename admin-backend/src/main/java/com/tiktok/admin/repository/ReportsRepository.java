package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Reports;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * 举报管理表 Repository
 */
@Repository
public interface ReportsRepository extends JpaRepository<Reports, Long>, JpaSpecificationExecutor<Reports> {

    /**
     * 统计指定时间范围内的举报数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 根据状态统计举报数量
     */
    long countByStatus(Integer status);
}