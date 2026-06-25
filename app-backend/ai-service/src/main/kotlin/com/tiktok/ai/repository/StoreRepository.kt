package com.tiktok.ai.repository

import com.tiktok.ai.entity.Store
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface StoreRepository : JpaRepository<Store, Long> {
    
    @Query("SELECT s FROM Store s WHERE s.status = 'ACTIVE'")
    fun findActiveStores(pageable: Pageable): Page<Store>
    
    @Query("SELECT s FROM Store s WHERE s.status = 'ACTIVE' AND s.name LIKE %:keyword%")
    fun searchByKeyword(@Param("keyword") keyword: String, pageable: Pageable): Page<Store>
    
    @Query("SELECT s FROM Store s WHERE s.status = 'ACTIVE' AND s.userId = :userId")
    fun findByUserId(@Param("userId") userId: Long): List<Store>
}
