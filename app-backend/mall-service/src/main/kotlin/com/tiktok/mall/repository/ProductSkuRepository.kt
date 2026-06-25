package com.tiktok.mall.repository

import com.tiktok.mall.entity.ProductSku
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ProductSkuRepository : JpaRepository<ProductSku, Long> {
    fun findByProductId(productId: Long): List<ProductSku>
}

