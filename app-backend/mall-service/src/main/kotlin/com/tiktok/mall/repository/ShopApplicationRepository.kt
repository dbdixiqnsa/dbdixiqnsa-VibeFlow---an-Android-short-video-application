package com.tiktok.mall.repository

import com.tiktok.mall.model.ShopApplication
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ShopApplicationRepository : JpaRepository<ShopApplication, Long> {
    fun findByUserId(userId: Long): List<ShopApplication>
}

