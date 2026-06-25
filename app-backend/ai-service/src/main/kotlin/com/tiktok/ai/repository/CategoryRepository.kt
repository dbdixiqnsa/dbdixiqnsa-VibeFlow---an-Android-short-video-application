package com.tiktok.ai.repository

import com.tiktok.ai.entity.Category
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface CategoryRepository : JpaRepository<Category, Long> {
    
    @Query("SELECT c FROM Category c WHERE c.isActive = true ORDER BY c.sortOrder ASC")
    fun findAllActiveCategories(pageable: Pageable): Page<Category>
    
    @Query("SELECT c FROM Category c WHERE c.isActive = true AND c.name LIKE %:keyword%")
    fun searchByKeyword(@Param("keyword") keyword: String, pageable: Pageable): Page<Category>
    
    @Query("SELECT c FROM Category c WHERE c.isActive = true AND c.storeId = :storeId")
    fun findByStoreId(@Param("storeId") storeId: Long, pageable: Pageable): Page<Category>
}
