package com.tiktok.ai.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import jakarta.persistence.*

/**
 * 商品实体，对应数据库表 `products`
 */
@Entity
@Table(name = "products")
class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "store_id", nullable = false)
    var storeId: Long = 0

    @Column(nullable = false)
    lateinit var title: String

    @Column
    var subtitle: String? = null

    @Column(columnDefinition = "TEXT")
    var description: String? = null

    @Column(length = 100)
    var brand: String? = null

    @Column(name = "category_id")
    var categoryId: Long? = null

    @Column(name = "category_type", length = 10)
    var categoryType: String? = "store"

    @Column(name = "base_price", precision = 12, scale = 2, nullable = false)
    lateinit var basePrice: BigDecimal

    @Column(name = "sales")
    var sales: Long = 0

    @Column(name = "is_active", columnDefinition = "TINYINT DEFAULT 1")
    var isActive: Boolean = true

    @Column(name = "is_deleted", columnDefinition = "TINYINT DEFAULT 0")
    var isDeleted: Boolean = false

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor()
}
