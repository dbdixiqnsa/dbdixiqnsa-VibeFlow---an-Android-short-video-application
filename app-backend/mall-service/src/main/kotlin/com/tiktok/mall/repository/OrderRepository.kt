package com.tiktok.mall.repository

import com.tiktok.mall.entity.Order
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface OrderRepository : JpaRepository<Order, Long> {
    fun findByOrderNo(orderNo: String): Order?
    fun findByUserId(userId: Long): List<Order>
}

