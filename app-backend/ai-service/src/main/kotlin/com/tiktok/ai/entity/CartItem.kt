package com.tiktok.ai.entity

import java.math.BigDecimal
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * 购物车项实体，对应表 `cart_items`
 */
@Entity
@Table(name = "cart_items")
class CartItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "cart_id", nullable = false)
    var cartId: Long = 0

    @Column(name = "sku_id")
    var skuId: Long? = null

    @Column(name = "product_id")
    var productId: Long? = null

    @Column(nullable = false)
    var quantity: Int = 0

    @Column(name = "price_at_added", precision = 12, scale = 2)
    var priceAtAdded: BigDecimal = BigDecimal.ZERO

    constructor()

    constructor(cartId: Long, skuId: Long?, productId: Long?, quantity: Int, priceAtAdded: BigDecimal) {
        this.cartId = cartId
        this.skuId = skuId
        this.productId = productId
        this.quantity = quantity
        this.priceAtAdded = priceAtAdded
    }
}
