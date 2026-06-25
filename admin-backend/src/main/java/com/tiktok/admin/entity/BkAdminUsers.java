package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import java.time.LocalDateTime;

/**
 * 后台管理员用户表
 */
@Data
@Entity
@Table(name = "bk_admin_users")
@EntityListeners(AuditingEntityListener.class)
public class BkAdminUsers {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username; // 登录用户名

    @Column(nullable = false)
    private String password; // 密码（bcrypt加密）

    @Column(unique = true)
    private String email; // 邮箱地址

    @Column(name = "display_name")
    private String displayName; // 显示名称

    private String phone; // 联系电话

    private String avatar; // 头像URL

    @Column(name = "is_active", columnDefinition = "TINYINT DEFAULT 1")
    private Integer isActive; // 是否激活：0-禁用，1-激活

    @Column(name = "is_super_admin", columnDefinition = "TINYINT DEFAULT 0")
    private Integer isSuperAdmin; // 是否超级管理员：0-否，1-是

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt; // 最后登录时间

    @Column(name = "last_login_ip", length = 45)
    private String lastLoginIp; // 最后登录IP

    @Column(name = "login_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long loginCount; // 登录次数统计

    @Column(name = "created_at", updatable = false)
    @CreatedDate
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    @LastModifiedDate
    private LocalDateTime updatedAt;
}