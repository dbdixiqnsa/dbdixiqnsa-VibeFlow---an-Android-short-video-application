package com.tiktok.mall.repository

import com.tiktok.mall.entity.CartItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface CartItemRepository : JpaRepository<CartItem, Long> {
    fun findByCartId(cartId: Long): List<CartItem>
    fun findByCartIdAndSkuId(cartId: Long, skuId: Long?): CartItem?
    fun deleteByCartIdAndSkuId(cartId: Long, skuId: Long?)
    fun findByCartIdAndProductId(cartId: Long, productId: Long?): CartItem?
    fun deleteByCartIdAndProductId(cartId: Long, productId: Long?)
}

