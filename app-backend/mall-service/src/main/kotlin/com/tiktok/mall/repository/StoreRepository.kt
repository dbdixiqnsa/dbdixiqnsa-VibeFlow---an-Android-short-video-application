package com.tiktok.mall.repository

import com.tiktok.mall.model.Store
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface StoreRepository : JpaRepository<Store, Long> {
    fun findByUserId(userId: Long): List<Store>
}

