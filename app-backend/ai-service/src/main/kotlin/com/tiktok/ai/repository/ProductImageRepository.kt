package com.tiktok.ai.repository

import com.tiktok.ai.entity.ProductImage
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ProductImageRepository : JpaRepository<ProductImage, Long> {
    fun findByProductIdOrderBySortOrderAsc(productId: Long): List<ProductImage>
}
