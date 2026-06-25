package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 举报管理表
 */
@Data
@Entity
@Table(name = "reports")
public class Reports {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reporter_id", nullable = false)
    private Long reporterId; // 举报者用户ID，关联users表

    @Column(nullable = false)
    private Integer type; // 举报类型：1-视频，2-用户，3-评论，4-直播

    @Column(name = "target_id", nullable = false)
    private Long targetId; // 被举报对象ID

    @Column(nullable = false)
    private Integer reason; // 举报原因：1-垃圾信息，2-违法违规，3-色情内容，4-暴力内容，5-其他

    @Column(columnDefinition = "TEXT")
    private String description; // 详细描述

    @Column(columnDefinition = "TINYINT DEFAULT 0")
    private Integer status; // 处理状态：0-待处理，1-已通过，2-已驳回，3-已处理

    @Column(name = "handler_id")
    private Long handlerId; // 处理人ID，关联users表

    @Column(name = "handle_result", columnDefinition = "TEXT")
    private String handleResult; // 处理结果说明

    private Integer penalty; // 处罚措施：1-警告，2-限制，3-封禁

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}