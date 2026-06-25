package com.tiktok.merchant.repository;

import com.tiktok.merchant.entity.ProductImages;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductImagesRepository extends JpaRepository<ProductImages, Long> {

    List<ProductImages> findByProductIdOrderBySortOrder(Long productId);
}