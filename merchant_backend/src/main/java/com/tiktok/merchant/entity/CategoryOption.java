package com.tiktok.merchant.entity;

public class CategoryOption {
    private Long id;
    private String name;
    private String type; // "store" or "admin"
    private String description;
    private Integer isActive;
    private AdminCategory adminCategory; // 管理员分类的详细信息
    private StoreAdminCategoryMapping mapping; // 映射信息

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getIsActive() {
        return isActive;
    }

    public void setIsActive(Integer isActive) {
        this.isActive = isActive;
    }

    public AdminCategory getAdminCategory() {
        return adminCategory;
    }

    public void setAdminCategory(AdminCategory adminCategory) {
        this.adminCategory = adminCategory;
    }

    public StoreAdminCategoryMapping getMapping() {
        return mapping;
    }

    public void setMapping(StoreAdminCategoryMapping mapping) {
        this.mapping = mapping;
    }
}