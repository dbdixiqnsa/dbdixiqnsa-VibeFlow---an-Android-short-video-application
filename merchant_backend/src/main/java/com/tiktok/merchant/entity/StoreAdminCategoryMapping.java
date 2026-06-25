package com.tiktok.merchant.entity;

import java.time.LocalDateTime;

public class StoreAdminCategoryMapping {
    private Long id;
    private Long storeId;
    private Long bkCategoryId;
    private String customName;
    private Integer sortOrder;
    private Integer isActive;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 关联的管理员分类信息
    private AdminCategory adminCategory;

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getStoreId() {
        return storeId;
    }

    public void setStoreId(Long storeId) {
        this.storeId = storeId;
    }

    public Long getBkCategoryId() {
        return bkCategoryId;
    }

    public void setBkCategoryId(Long bkCategoryId) {
        this.bkCategoryId = bkCategoryId;
    }

    public String getCustomName() {
        return customName;
    }

    public void setCustomName(String customName) {
        this.customName = customName;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Integer getIsActive() {
        return isActive;
    }

    public void setIsActive(Integer isActive) {
        this.isActive = isActive;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public AdminCategory getAdminCategory() {
        return adminCategory;
    }

    public void setAdminCategory(AdminCategory adminCategory) {
        this.adminCategory = adminCategory;
    }
}