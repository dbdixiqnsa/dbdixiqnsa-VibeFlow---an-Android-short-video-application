package com.tiktok.mall.repository

import com.tiktok.mall.model.ShopApplicationDocument
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ShopApplicationDocumentRepository : JpaRepository<ShopApplicationDocument, Long> {
    fun findByApplicationId(applicationId: Long): List<ShopApplicationDocument>
}

