package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户角色关联表
 */
@Data
@Entity
@Table(name = "bk_user_roles")
public class BkUserRoles {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId; // 用户ID

    @Column(name = "role_id", nullable = false)
    private Long roleId; // 角色ID

    @Column(name = "assigned_by")
    private Long assignedBy; // 分配人ID

    @Column(name = "assigned_at")
    private LocalDateTime assignedAt; // 分配时间

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    // 多对一关联
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private BkAdminUsers user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id", insertable = false, updatable = false)
    private BkRoles role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by", insertable = false, updatable = false)
    private BkAdminUsers assignedByUser;
}