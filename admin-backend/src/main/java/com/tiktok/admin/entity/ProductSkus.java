package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品SKU表
 */
@Data
@Entity
@Table(name = "product_skus")
public class ProductSkus {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId; // 关联商品ID

    @Column(name = "sku_code")
    private String skuCode; // 商家/平台SKU编码

    @Column(columnDefinition = "JSON")
    private String attrs; // 规格JSON，例如 {"color":"白","容量":"128G"}

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price; // SKU 价格

    @Column(name = "market_price", precision = 12, scale = 2)
    private BigDecimal marketPrice; // 划线价/市场价

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}