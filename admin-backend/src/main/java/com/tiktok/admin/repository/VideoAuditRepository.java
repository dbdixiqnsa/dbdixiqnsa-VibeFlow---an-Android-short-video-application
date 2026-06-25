package com.tiktok.admin.repository;

import com.tiktok.admin.entity.VideoAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface VideoAuditRepository extends JpaRepository<VideoAudit, Long> {
    
    // 根据视频ID查询审核记录
    Optional<VideoAudit> findByVideoId(Long videoId);
    
    // 根据审核状态查询视频列表
    Page<VideoAudit> findByAuditStatus(Integer auditStatus, Pageable pageable);
    
    // 根据审核状态和创建时间范围查询
    Page<VideoAudit> findByAuditStatusAndCreatedAtBetween(Integer auditStatus, LocalDateTime startDate, LocalDateTime endDate, Pageable pageable);
    
    // 根据创建时间范围查询
    Page<VideoAudit> findByCreatedAtBetween(LocalDateTime startDate, LocalDateTime endDate, Pageable pageable);
    
    // 查询用户的视频审核记录
    List<VideoAudit> findByUserId(Long userId);
    
    // 查询待审核视频数量
    long countByAuditStatus(Integer auditStatus);
    
    // 更新审核状态
    @Modifying
    @Query("UPDATE VideoAudit v SET v.auditStatus = :status, v.auditResult = :result, v.auditorId = :auditorId, v.rejectReason = :reason WHERE v.videoId = :videoId")
    int updateAuditStatus(@Param("videoId") Long videoId, @Param("status") Integer status, 
                          @Param("result") String result, @Param("reason") String reason,
                          @Param("auditorId") Long auditorId);
}
