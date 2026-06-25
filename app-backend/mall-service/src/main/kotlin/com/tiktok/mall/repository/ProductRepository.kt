package com.tiktok.mall.repository

import com.tiktok.mall.entity.Product
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 商品仓库
 */
@Repository
interface ProductRepository : JpaRepository<Product, Long> {
    fun findByIdAndIsActiveTrueAndIsDeletedFalse(id: Long): Product?

    // 分页查询所有上架且未删除的商品，按创建时间倒序
    fun findByIsActiveTrueAndIsDeletedFalseOrderByCreatedAtDesc(pageable: Pageable): Page<Product>

    // 根据店铺ID查询商品（用于筛选正常营业的店铺）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds ORDER BY p.createdAt DESC")
    fun findByStoreIdsAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>, pageable: Pageable): Page<Product>

    // 根据店铺ID按销量排序（使用原始SQL对 order_items 汇总销量）
    @Query(value = "SELECT p.* FROM products p WHERE p.is_active = 1 AND p.is_deleted = 0 AND p.store_id IN (:storeIds) ORDER BY p.sales DESC",
           countQuery = "SELECT COUNT(p.id) FROM products p WHERE p.is_active = 1 AND p.is_deleted = 0 AND p.store_id IN (:storeIds)",
           nativeQuery = true)
    fun findByStoreIdsOrderBySalesDesc(@Param("storeIds") storeIds: List<Long>, pageable: Pageable): Page<Product>

    // 根据分类查询商品（支持分类类型）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.categoryId = :categoryId AND p.categoryType = :categoryType ORDER BY p.createdAt DESC")
    fun findByCategoryIdAndTypeAndActiveAndNotDeleted(@Param("categoryId") categoryId: Long, @Param("categoryType") categoryType: String, pageable: Pageable): Page<Product>

    // 根据店铺ID和分类查询商品（支持分类类型）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds AND p.categoryId = :categoryId AND p.categoryType = :categoryType ORDER BY p.createdAt DESC")
    fun findByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>, @Param("categoryId") categoryId: Long, @Param("categoryType") categoryType: String, pageable: Pageable): Page<Product>

    // 兼容性方法：根据分类查询商品（不考虑分类类型）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.categoryId = :categoryId ORDER BY p.createdAt DESC")
    fun findByCategoryIdAndActiveAndNotDeleted(@Param("categoryId") categoryId: Long, pageable: Pageable): Page<Product>

    // 兼容性方法：根据店铺ID和分类查询商品（不考虑分类类型）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds AND p.categoryId = :categoryId ORDER BY p.createdAt DESC")
    fun findByStoreIdsAndCategoryIdAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>, @Param("categoryId") categoryId: Long, pageable: Pageable): Page<Product>

    // count helpers used for prioritized merging
    @Query("SELECT COUNT(p) FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds AND p.categoryId = :categoryId AND p.categoryType = :categoryType")
    fun countByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>, @Param("categoryId") categoryId: Long, @Param("categoryType") categoryType: String): Long

    @Query("SELECT COUNT(p) FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds AND p.categoryId = :categoryId")
    fun countByStoreIdsAndCategoryIdAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>, @Param("categoryId") categoryId: Long): Long

    @Query("SELECT COUNT(p) FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId = :storeId AND p.categoryId = :categoryId AND p.categoryType = :categoryType")
    fun countByStoreIdAndCategoryIdAndTypeAndActiveAndNotDeleted(@Param("storeId") storeId: Long, @Param("categoryId") categoryId: Long, @Param("categoryType") categoryType: String): Long

    @Query("SELECT COUNT(p) FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId = :storeId AND p.categoryId = :categoryId")
    fun countByStoreIdAndCategoryIdAndActiveAndNotDeleted(@Param("storeId") storeId: Long, @Param("categoryId") categoryId: Long): Long

    // 随机获取商品（用于推荐）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false ORDER BY RAND()")
    fun findRandomProductsNotDeleted(pageable: Pageable): Page<Product>

    // 随机获取指定店铺的商品（用于推荐）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds ORDER BY RAND()")
    fun findRandomProductsByStoreIdsNotDeleted(@Param("storeIds") storeIds: List<Long>, pageable: Pageable): Page<Product>

    // 统计其他店铺的商品总数（不按分类）
    @Query("SELECT COUNT(p) FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds")
    fun countByStoreIdsAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>): Long

    // 统计当前店铺的商品总数（不按分类）
    @Query("SELECT COUNT(p) FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId = :storeId")
    fun countByStoreIdAndActiveAndNotDeleted(@Param("storeId") storeId: Long): Long

    // 系统分类查询：根据系统分类ID查询商品（当categoryType为'admin'时，categoryId直接指向bk_product_categories表的ID）
    // 所以我们直接使用现有的findByCategoryIdAndTypeAndActiveAndNotDeleted方法即可

    // 模糊搜索商品（根据标题）
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ORDER BY p.createdAt DESC")
    fun findByTitleContainingIgnoreCaseAndActiveAndNotDeleted(@Param("keyword") keyword: String, pageable: Pageable): Page<Product>

    // 根据店铺ID和关键词模糊搜索商品
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds AND LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ORDER BY p.createdAt DESC")
    fun findByStoreIdsAndTitleContainingIgnoreCaseAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>, @Param("keyword") keyword: String, pageable: Pageable): Page<Product>

    // 根据分类和关键词模糊搜索商品
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.categoryId = :categoryId AND p.categoryType = :categoryType AND LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ORDER BY p.createdAt DESC")
    fun findByCategoryIdAndTypeAndKeywordAndActiveAndNotDeleted(@Param("categoryId") categoryId: Long, @Param("categoryType") categoryType: String, @Param("keyword") keyword: String, pageable: Pageable): Page<Product>

    // 根据店铺ID、分类和关键词模糊搜索商品
    @Query("SELECT p FROM Product p WHERE p.isActive = true AND p.isDeleted = false AND p.storeId IN :storeIds AND p.categoryId = :categoryId AND p.categoryType = :categoryType AND LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ORDER BY p.createdAt DESC")
    fun findByStoreIdsAndCategoryIdAndTypeAndKeywordAndActiveAndNotDeleted(@Param("storeIds") storeIds: List<Long>, @Param("categoryId") categoryId: Long, @Param("categoryType") categoryType: String, @Param("keyword") keyword: String, pageable: Pageable): Page<Product>
}

