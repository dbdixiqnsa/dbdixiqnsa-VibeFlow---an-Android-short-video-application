package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.Column
import javax.persistence.Entity
import javax.persistence.GeneratedValue
import javax.persistence.GenerationType
import javax.persistence.Id
import javax.persistence.Table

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

    // JPA需要的无参构造函数
    constructor()

    // 主要的构造函数
    constructor(
        id: Long = 0,
        productId: Long,
        url: String,
        sortOrder: Int = 0,
        createdAt: LocalDateTime = LocalDateTime.now()
    ) {
        this.id = id
        this.productId = productId
        this.url = url
        this.sortOrder = sortOrder
        this.createdAt = createdAt
    }
}

