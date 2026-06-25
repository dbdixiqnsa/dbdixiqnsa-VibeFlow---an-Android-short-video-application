package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户限流配置表
 */
@Data
@Entity
@Table(name = "user_rate_limits")
public class UserRateLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId; // 用户ID

    @Column(name = "rate_limit_level", nullable = false)
    private Double rateLimitLevel; // 限流等级：1.0正常，0.8轻度，0.5中度，0.2重度，0完全限制

    @Column(name = "reason")
    private String reason; // 限流原因

    @Column(name = "operator_id")
    private Long operatorId; // 操作员ID（管理员）

    @Column(name = "started_at")
    private LocalDateTime startedAt; // 限流开始时间

    @Column(name = "ended_at")
    private LocalDateTime endedAt; // 限流结束时间

    @Column(name = "is_active")
    private Integer isActive; // 是否生效：0-已失效，1-生效中

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // 限流等级常量
    public static final double LEVEL_NORMAL = 1.0;
    public static final double LEVEL_LIGHT = 0.8;
    public static final double LEVEL_MEDIUM = 0.5;
    public static final double LEVEL_HEAVY = 0.2;
    public static final double LEVEL_BLOCKED = 0.0;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        startedAt = LocalDateTime.now();
        if (isActive == null) {
            isActive = 1;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
