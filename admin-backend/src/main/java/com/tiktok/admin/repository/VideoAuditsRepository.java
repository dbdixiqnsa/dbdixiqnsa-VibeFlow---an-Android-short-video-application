package com.tiktok.admin.repository;

import com.tiktok.admin.entity.VideoAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 视频审核表 Repository
 */
@Repository
public interface VideoAuditsRepository extends JpaRepository<VideoAudit, Long> {

    /**
     * 根据审核状态统计视频数
     */
    long countByAuditStatus(Integer auditStatus);

    /**
     * 根据视频ID统计
     */
    long countByVideoId(Long videoId);
}