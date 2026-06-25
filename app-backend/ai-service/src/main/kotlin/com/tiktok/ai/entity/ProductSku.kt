package com.tiktok.ai.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import jakarta.persistence.*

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

    constructor()
}
