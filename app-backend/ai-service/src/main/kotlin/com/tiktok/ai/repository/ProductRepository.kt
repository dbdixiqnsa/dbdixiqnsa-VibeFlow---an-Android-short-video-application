package com.tiktok.ai.repository

import com.tiktok.ai.entity.Product
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface ProductRepository : JpaRepository<Product, Long> {

    fun findByIdAndIsActiveTrueAndIsDeletedFalse(id: Long): Product?
    
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false ORDER BY p.sales DESC")
    fun findTopProducts(pageable: Pageable): Page<Product>
    
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false")
    fun findAllActive(pageable: Pageable): Page<Product>
    
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND " +
           "(p.title LIKE %:keyword% OR p.subtitle LIKE %:keyword% OR p.description LIKE %:keyword%)")
    fun searchByKeyword(@Param("keyword") keyword: String, pageable: Pageable): Page<Product>
    
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.categoryId = :categoryId")
    fun findByCategoryId(@Param("categoryId") categoryId: Long, pageable: Pageable): Page<Product>
    
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false ORDER BY p.createdAt DESC")
    fun findLatestProducts(pageable: Pageable): Page<Product>
}
