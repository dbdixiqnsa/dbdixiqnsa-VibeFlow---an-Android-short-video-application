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
 * 购物车项实体，对应表 `cart_items`
 */
@Entity
@Table(name = "cart_items")
data class CartItem(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "cart_id", nullable = false)
    val cartId: Long,

    @Column(name = "sku_id")
    val skuId: Long?,

    @Column(name = "product_id")
    val productId: Long?,

    @Column(nullable = false)
    val quantity: Int = 1,

    @Column(name = "price_at_added", precision = 12, scale = 2, nullable = false)
    val priceAtAdded: BigDecimal = BigDecimal.ZERO,

    @Column(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at")
    val updatedAt: LocalDateTime = LocalDateTime.now()
) {
    // JPA requires a no-arg constructor. Provide a protected one for Hibernate.
    @Suppress("unused")
    protected constructor() : this(0, 0, null, null, 1, BigDecimal.ZERO, LocalDateTime.now(), LocalDateTime.now())
}

