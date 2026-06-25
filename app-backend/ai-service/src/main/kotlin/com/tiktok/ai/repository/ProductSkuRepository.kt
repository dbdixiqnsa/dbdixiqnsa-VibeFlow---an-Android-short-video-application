package com.tiktok.ai.repository

import com.tiktok.ai.entity.ProductSku
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ProductSkuRepository : JpaRepository<ProductSku, Long> {
    fun findByProductId(productId: Long): List<ProductSku>
}
