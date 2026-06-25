package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品表
 */
@Data
@Entity
@Table(name = "products")
public class Products {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId; // 商家ID，关联stores表

    @Column(nullable = false)
    private String title; // 商品标题

    private String subtitle; // 副标题

    @Column(columnDefinition = "TEXT")
    private String description; // 商品详细描述（HTML/富文本）

    private String brand; // 品牌

    @Column(name = "category_id")
    private Long categoryId; // 类目ID

    @Column(name = "category_type", length = 10)
    private String categoryType; // 类目类型：store-店铺分类，admin-平台分类

    @Column(name = "base_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePrice; // 基准价格

    private Long sales; // 销量

    @Column(name = "is_active")
    private Integer isActive; // 是否上架：0-下架，1-上架

    @Column(name = "is_deleted", nullable = false)
    private Integer isDeleted; // 是否删除：0-未删除，1-已删除

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
