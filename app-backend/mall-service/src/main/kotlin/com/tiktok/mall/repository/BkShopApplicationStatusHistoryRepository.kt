package com.tiktok.mall.repository

import com.tiktok.mall.model.BkShopApplicationStatusHistory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface BkShopApplicationStatusHistoryRepository : JpaRepository<BkShopApplicationStatusHistory, Long> {
    fun findByApplicationId(applicationId: Long): List<BkShopApplicationStatusHistory>
}

