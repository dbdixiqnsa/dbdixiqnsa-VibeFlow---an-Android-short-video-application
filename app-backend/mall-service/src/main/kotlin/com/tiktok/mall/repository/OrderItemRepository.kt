package com.tiktok.mall.repository

import com.tiktok.mall.entity.OrderItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface OrderItemRepository : JpaRepository<OrderItem, Long> {
    fun findByOrderId(orderId: Long): List<OrderItem>
    fun findByOrderIdAndProductId(orderId: Long, productId: Long): OrderItem?
}

