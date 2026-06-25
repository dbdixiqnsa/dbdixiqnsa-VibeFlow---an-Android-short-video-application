package com.tiktok.merchant.repository;

import com.tiktok.merchant.entity.Products;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductRepository extends JpaRepository<Products, Long> {

    List<Products> findByIsActiveOrderByCreatedAtDesc(Integer isActive);
    List<Products> findByIsActiveAndIsDeletedOrderByCreatedAtDesc(Integer isActive, Integer isDeleted);

    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.categoryId = :categoryId AND p.isActive = :isActive AND p.isDeleted = 0")
    List<Products> findByStoreIdAndCategoryIdAndIsActiveAndNotDeleted(@Param("storeId") Long storeId, @Param("categoryId") Long categoryId, @Param("isActive") Integer isActive);

    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.categoryId = :categoryId AND p.categoryType = :categoryType AND p.isActive = :isActive AND p.isDeleted = 0")
    List<Products> findByStoreIdAndCategoryIdAndCategoryTypeAndIsActiveAndNotDeleted(@Param("storeId") Long storeId, @Param("categoryId") Long categoryId, @Param("categoryType") String categoryType, @Param("isActive") Integer isActive);

    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.categoryId = :categoryId AND p.categoryType = :categoryType AND p.isDeleted = :isDeleted")
    List<Products> findByStoreIdAndCategoryIdAndCategoryTypeAndIsDeleted(@Param("storeId") Long storeId, @Param("categoryId") Long categoryId, @Param("categoryType") String categoryType, @Param("isDeleted") Integer isDeleted);

    List<Products> findByTitleContainingAndIsActiveAndIsDeleted(String title, Integer isActive, Integer isDeleted);

    List<Products> findByTitleContainingAndIsDeleted(String title, Integer isDeleted);

    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.categoryId = :categoryId AND p.isDeleted = :isDeleted")
    List<Products> findByStoreIdAndCategoryIdAndIsDeleted(@Param("storeId") Long storeId, @Param("categoryId") Long categoryId, @Param("isDeleted") Integer isDeleted);

    List<Products> findByIsDeletedOrderByCreatedAtDesc(Integer isDeleted);

    // 添加按 storeId 查询的方法
    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.isActive = :isActive AND p.isDeleted = :isDeleted ORDER BY p.createdAt DESC")
    List<Products> findByStoreIdAndIsActiveAndIsDeletedOrderByCreatedAtDesc(@Param("storeId") Long storeId, @Param("isActive") Integer isActive, @Param("isDeleted") Integer isDeleted);

    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.isDeleted = :isDeleted ORDER BY p.createdAt DESC")
    List<Products> findByStoreIdAndIsDeletedOrderByCreatedAtDesc(@Param("storeId") Long storeId, @Param("isDeleted") Integer isDeleted);

    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.title LIKE %:keyword% AND p.isActive = :isActive AND p.isDeleted = :isDeleted")
    List<Products> findByStoreIdAndTitleContainingAndIsActiveAndIsDeleted(@Param("storeId") Long storeId, @Param("keyword") String keyword, @Param("isActive") Integer isActive, @Param("isDeleted") Integer isDeleted);

    @Query("SELECT p FROM Products p WHERE p.storeId = :storeId AND p.title LIKE %:keyword% AND p.isDeleted = :isDeleted")
    List<Products> findByStoreIdAndTitleContainingAndIsDeleted(@Param("storeId") Long storeId, @Param("keyword") String keyword, @Param("isDeleted") Integer isDeleted);
}