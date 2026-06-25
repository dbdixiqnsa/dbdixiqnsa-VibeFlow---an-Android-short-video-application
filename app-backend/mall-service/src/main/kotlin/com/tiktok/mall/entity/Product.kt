package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.Column
import javax.persistence.Entity
import javax.persistence.GeneratedValue
import javax.persistence.GenerationType
import javax.persistence.Id
import javax.persistence.Table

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

    // JPA需要的无参构造函数
    constructor()

    // 主要的构造函数
    constructor(
        id: Long = 0,
        storeId: Long,
        title: String,
        subtitle: String? = null,
        description: String? = null,
        brand: String? = null,
        categoryId: Long? = null,
        categoryType: String? = "store",
        basePrice: BigDecimal,
        isActive: Boolean = true,
        isDeleted: Boolean = false,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) {
        this.id = id
        this.storeId = storeId
        this.title = title
        this.subtitle = subtitle
        this.description = description
        this.brand = brand
        this.categoryId = categoryId
        this.categoryType = categoryType
        this.basePrice = basePrice
        this.isActive = isActive
        this.isDeleted = isDeleted
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }
}

