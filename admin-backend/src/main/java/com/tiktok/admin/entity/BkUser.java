package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 后台用户表（app后端使用）
 */
@Data
@Entity
@Table(name = "bk_admin_users")
public class BkUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId; // 关联用户表ID，关联 users(id)

    @Column(nullable = false)
    private String username; // 用户名，冗余字段方便查询

    private String nickname; // 昵称

    private String avatar; // 头像URL

    @Column(columnDefinition = "VARCHAR(20) DEFAULT 'user'")
    private String role; // 用户角色：user-普通用户, vip-VIP用户, creator-创作者, merchant-商家

    @Column(columnDefinition = "INT DEFAULT 1")
    private Integer level; // 用户等级

    @Column(columnDefinition = "BIGINT DEFAULT 0")
    private Long experience; // 用户经验值

    @Column(columnDefinition = "TINYINT DEFAULT 1")
    private Integer status; // 用户状态：0-禁用，1-正常，2-禁言，3-封号

    @Column(name = "is_verified", columnDefinition = "TINYINT DEFAULT 0")
    private Integer isVerified; // 是否实名认证：0-未认证，1-已认证

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt; // 实名认证时间

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt; // 最后登录时间

    @Column(name = "login_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long loginCount; // 登录次数统计

    @Column(columnDefinition = "JSON")
    private String deviceInfo; // 设备信息，用于风控

    @Column(name = "ip_address")
    private String ipAddress; // 最后登录IP

    private String location; // 地理位置

    @Column(columnDefinition = "JSON")
    private String preferences; // 用户偏好设置

    @Column(columnDefinition = "JSON")
    private String tags; // 用户标签，用于推荐

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}