package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 店铺选择管理员分类的映射表
 */
@Data
@Entity
@Table(name = "store_bk_category_mapping")
public class StoreBkCategoryMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId; // 店铺ID，关联stores表

    @Column(name = "bk_category_id", nullable = false)
    private Long bkCategoryId; // 管理员分类ID，关联bk_product_categories表

    @Column(name = "custom_name")
    private String customName; // 商家自定义名称（可选，不填则使用管理员分类名称）

    @Column(name = "sort_order", columnDefinition = "INT DEFAULT 0")
    private Integer sortOrder; // 在店铺中的排序顺序，越小越靠前

    @Column(name = "is_active", columnDefinition = "TINYINT DEFAULT 1")
    private Integer isActive; // 是否在该店铺启用：0-禁用，1-启用

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // 关联店铺
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id", referencedColumnName = "id", insertable = false, updatable = false)
    private Stores store;

    // 关联管理员分类
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bk_category_id", referencedColumnName = "id", insertable = false, updatable = false)
    private BkProductCategories bkCategory;

    // 获取店铺名称（用于显示）
    public String getStoreName() {
        return store != null ? store.getName() : null;
    }

    // 获取管理员分类名称（用于显示）
    public String getBkCategoryName() {
        return bkCategory != null ? bkCategory.getName() : null;
    }

    // 获取显示名称（优先使用自定义名称，否则使用管理员分类名称）
    public String getDisplayName() {
        return customName != null && !customName.trim().isEmpty() ? customName : getBkCategoryName();
    }
}