package com.tiktok.admin.repository;

import com.tiktok.admin.entity.ProductSkus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * 商品SKU表 Repository
 */
@Repository
public interface ProductSkusRepository extends JpaRepository<ProductSkus, Long>, JpaSpecificationExecutor<ProductSkus> {
}