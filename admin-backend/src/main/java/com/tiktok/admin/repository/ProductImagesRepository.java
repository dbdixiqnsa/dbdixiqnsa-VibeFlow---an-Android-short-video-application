package com.tiktok.admin.repository;

import com.tiktok.admin.entity.ProductImages;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 商品图片 Repository
 */
@Repository
public interface ProductImagesRepository extends JpaRepository<ProductImages, Long> {

    /**
     * 按商品ID查询图片列表（按排序字段升序）
     */
    List<ProductImages> findByProductIdOrderBySortOrderAsc(Long productId);
}
