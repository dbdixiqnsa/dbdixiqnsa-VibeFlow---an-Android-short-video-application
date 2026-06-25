package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Videos;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 视频信息表 Repository
 */
@Repository
public interface VideosRepository extends JpaRepository<Videos, Long>, JpaSpecificationExecutor<Videos> {

    /**
     * 统计指定时间范围内的视频上传数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 根据状态统计视频数量
     */
    long countByStatus(Integer status);

    /**
     * 根据审核状态统计视频数量
     */
    long countByAuditStatus(Integer auditStatus);

    /**
     * 按状态分组统计视频数
     */
    @Query("SELECT v.status, COUNT(v) FROM Videos v GROUP BY v.status")
    List<Object[]> countByStatus();

    /**
     * 统计观看量小于指定值的视频数
     */
    long countByViewCountLessThan(Long viewCount);

    /**
     * 统计观看量在范围内的视频数
     */
    long countByViewCountBetween(Long minCount, Long maxCount);

    /**
     * 统计观看量大于指定值的视频数
     */
    long countByViewCountGreaterThan(Long viewCount);

    /**
     * 统计创建时间之后的视频数
     */
    long countByCreatedAtAfter(LocalDateTime dateTime);
}