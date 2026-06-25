package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Products;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * 商品表 Repository
 */
@Repository
public interface ProductsRepository extends JpaRepository<Products, Long>, JpaSpecificationExecutor<Products> {

    /**
     * 统计指定时间范围内的商品数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 按商家ID查询商品
     */
    Page<Products> findByStoreId(Long storeId, Pageable pageable);

    /**
     * 按商家ID和关键词查询商品
     */
    Page<Products> findByStoreIdAndTitleContaining(Long storeId, String title, Pageable pageable);

    /**
     * 按关键词查询商品
     */
    Page<Products> findByTitleContaining(String title, Pageable pageable);

    /**
     * 根据激活状态统计商品数
     */
    long countByIsActive(Integer isActive);

    /**
     * 统计创建时间之后的商品数
     */
    long countByCreatedAtAfter(LocalDateTime dateTime);
}