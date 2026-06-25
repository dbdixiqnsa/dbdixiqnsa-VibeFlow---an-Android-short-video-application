package com.tiktok.mall.repository

import com.tiktok.mall.entity.Inventory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface InventoryRepository : JpaRepository<Inventory, Long> {
    fun findBySkuId(skuId: Long): Inventory?
}

