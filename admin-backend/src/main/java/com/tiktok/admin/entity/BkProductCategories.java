package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 管理员分配的商品种类表
 */
@Data
@Entity
@Table(name = "bk_product_categories")
public class BkProductCategories {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name; // 分类名称

    @Column(columnDefinition = "TEXT")
    private String description; // 分类描述

    @Column(name = "is_active", columnDefinition = "TINYINT DEFAULT 1")
    private Integer isActive; // 是否启用：0-禁用，1-启用

    @Column(name = "created_by", nullable = false)
    private Long createdBy; // 创建者ID，关联bk_admin_users表

    @Column(name = "updated_by")
    private Long updatedBy; // 最后更新者ID，关联bk_admin_users表

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // 关联创建者和更新者
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", referencedColumnName = "id", insertable = false, updatable = false)
    private BkAdminUsers createdByUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by", referencedColumnName = "id", insertable = false, updatable = false)
    private BkAdminUsers updatedByUser;

    // 获取创建者名称（用于显示）
    public String getCreatedByUserName() {
        return createdByUser != null ? createdByUser.getDisplayName() : null;
    }

    // 获取更新者名称（用于显示）
    public String getUpdatedByUserName() {
        return updatedByUser != null ? updatedByUser.getDisplayName() : null;
    }
}