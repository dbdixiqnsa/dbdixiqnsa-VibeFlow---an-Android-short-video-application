package com.tiktok.merchant.repository;

import com.tiktok.merchant.entity.ProductSkus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductSkusRepository extends JpaRepository<ProductSkus, Long> {

    List<ProductSkus> findByProductId(Long productId);

    void deleteByProductId(Long productId);
}