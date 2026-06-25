package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 视频审核记录表
 */
@Data
@Entity
@Table(name = "video_audits")
public class VideoAudit {

    // 审核状态常量
    public static final int STATUS_PENDING = 0;
    public static final int STATUS_APPROVED = 1;
    public static final int STATUS_REJECTED = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "video_id", nullable = false)
    private Long videoId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "auditor_id")
    private Long auditorId;

    @Column(name = "audit_status", nullable = false)
    private Integer auditStatus;

    @Column(name = "audit_result")
    private String auditResult;

    @Column(name = "reject_reason")
    private String rejectReason;

    @Column(name = "audit_type")
    private Integer auditType;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}