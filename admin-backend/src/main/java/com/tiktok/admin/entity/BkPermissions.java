package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 权限表
 */
@Data
@Entity
@Table(name = "bk_permissions")
public class BkPermissions {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "permission_code", unique = true, nullable = false)
    private String permissionCode; // 权限代码

    @Column(name = "permission_name", nullable = false)
    private String permissionName; // 权限名称

    @Column(columnDefinition = "TEXT")
    private String description; // 权限描述

    private String module; // 所属模块

    private String resource; // 资源标识

    private String action; // 操作类型：view,create,update,delete,audit等

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}