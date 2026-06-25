package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.util.Date;

/**
 * 商品图片表
 */
@Data
@Entity
@Table(name = "product_images")
public class ProductImages {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(name = "sort_order")
    private Integer sortOrder;

    @Column(name = "created_at", updatable = false)
    private Date createdAt;
}
