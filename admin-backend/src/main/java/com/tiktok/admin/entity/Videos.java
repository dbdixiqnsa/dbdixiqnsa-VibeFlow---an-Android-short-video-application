package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 视频信息表
 */
@Data
@Entity
@Table(name = "videos")
public class Videos {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId; // 发布者用户ID，关联users表

    @Column(nullable = false)
    private String title; // 视频标题

    @Column(columnDefinition = "TEXT")
    private String description; // 视频描述/简介

    private String cover; // 视频封面图URL

    @Column(name = "video_url", nullable = false)
    private String videoUrl; // 视频文件存储URL

    @Column(nullable = false)
    private Long duration; // 视频时长（秒）

    @Column(nullable = false)
    private Long size; // 视频文件大小（字节）

    @Column(nullable = false)
    private Integer width; // 视频宽度（像素）

    @Column(nullable = false)
    private Integer height; // 视频高度（像素）

    @Column(nullable = false)
    private Integer fps; // 视频帧率（FPS）

    @Column(nullable = false)
    private Long bitrate; // 视频码率（bps）

    @Column(nullable = false)
    private String format; // 视频格式（mp4, avi, mov等）

    @Column(columnDefinition = "JSON")
    private String tags; // 视频标签数组，用于分类和搜索

    @Column(columnDefinition = "TINYINT DEFAULT 0")
    private Integer privacy; // 隐私设置：0-公开，1-仅关注者，2-私密

    @Column(columnDefinition = "TINYINT DEFAULT 1")
    private Integer status; // 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架

    @Column(name = "audit_status", columnDefinition = "TINYINT DEFAULT 0")
    private Integer auditStatus; // 审核状态：0-待审核，1-审核中，2-通过，3-拒绝

    @Column(name = "audit_time")
    private LocalDateTime auditTime; // 审核时间

    @Column(name = "audit_admin_id")
    private Long auditAdminId; // 审核管理员ID

    @Column(name = "audit_reason", length = 500)
    private String auditReason; // 审核拒绝原因

    @Column(name = "view_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long viewCount; // 观看次数统计

    @Column(name = "like_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long likeCount; // 点赞次数统计

    @Column(name = "comment_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long commentCount; // 评论次数统计

    @Column(name = "share_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long shareCount; // 分享次数统计

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}