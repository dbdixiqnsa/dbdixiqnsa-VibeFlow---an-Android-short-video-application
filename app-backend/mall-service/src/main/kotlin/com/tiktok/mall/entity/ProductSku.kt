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
 * 商品 SKU 实体，对应表 `product_skus`
 */
@Entity
@Table(name = "product_skus")
class ProductSku {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "product_id", nullable = false)
    var productId: Long = 0

    @Column(name = "sku_code", length = 100)
    var skuCode: String? = null

    @Column(name = "attrs", length = 100)
    var attrs: String? = null

    @Column(nullable = false, precision = 12, scale = 2)
    lateinit var price: BigDecimal

    @Column(name = "market_price", precision = 12, scale = 2)
    var marketPrice: BigDecimal? = null

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    // JPA需要的无参构造函数
    constructor()

    // 主要的构造函数
    constructor(
        id: Long = 0,
        productId: Long,
        skuCode: String? = null,
        attrs: String? = null,
        price: BigDecimal,
        marketPrice: BigDecimal? = null,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) {
        this.id = id
        this.productId = productId
        this.skuCode = skuCode
        this.attrs = attrs
        this.price = price
        this.marketPrice = marketPrice
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }
}

