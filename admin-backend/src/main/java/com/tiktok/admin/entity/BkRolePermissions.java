package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 角色权限关联表
 */
@Data
@Entity
@Table(name = "bk_role_permissions")
public class BkRolePermissions {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "role_id", nullable = false)
    private Long roleId; // 角色ID

    @Column(name = "permission_id", nullable = false)
    private Long permissionId; // 权限ID

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    // 多对一关联
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id", insertable = false, updatable = false)
    private BkRoles role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "permission_id", insertable = false, updatable = false)
    private BkPermissions permission;
}