package com.tiktok.ai.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import jakarta.persistence.*

/**
 * 商品图片实体，对应表 `product_images`
 */
@Entity
@Table(name = "product_images")
class ProductImage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "product_id", nullable = false)
    var productId: Long = 0

    @Column(length = 500, nullable = false)
    lateinit var url: String

    @Column(name = "sort_order", nullable = false)
    var sortOrder: Int = 0

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    constructor()
}
