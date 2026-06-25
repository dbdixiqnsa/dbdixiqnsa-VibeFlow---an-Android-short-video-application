package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 角色表
 */
@Data
@Entity
@Table(name = "bk_roles")
public class BkRoles {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "role_code", unique = true, nullable = false)
    private String roleCode; // 角色代码

    @Column(name = "role_name", nullable = false)
    private String roleName; // 角色名称

    @Column(columnDefinition = "TEXT")
    private String description; // 角色描述

    @Column(name = "is_system", columnDefinition = "TINYINT DEFAULT 0")
    private Integer isSystem; // 是否系统角色：0-否，1-是（系统角色不可删除）

    @Column(name = "sort_order", columnDefinition = "INT DEFAULT 0")
    private Integer sortOrder; // 排序顺序

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}