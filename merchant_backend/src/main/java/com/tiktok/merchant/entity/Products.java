package com.tiktok.merchant.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "products")
public class Products {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id")
    private Long storeId;

    @Column(nullable = false, length = 15)
    private String title;

    @Column(length = 15)
    private String subtitle;

    @Column(length = 30)
    private String description;

    private String brand;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "category_type", columnDefinition = "ENUM('store', 'admin') DEFAULT 'store'")
    private String categoryType;

    @Column(name = "base_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePrice;

    @Column(name = "is_active", nullable = false)
    private Integer isActive = 1;
    
    @Column(name = "is_deleted", nullable = false)
    private Integer isDeleted = 0;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}