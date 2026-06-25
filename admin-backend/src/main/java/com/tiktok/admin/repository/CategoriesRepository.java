package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Categories;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 商品分类表 Repository
 */
@Repository
public interface CategoriesRepository extends JpaRepository<Categories, Long> {

    /**
     * 统计分类总数
     */
    long count();

    /**
     * 根据激活状态统计分类数
     */
    long countByIsActive(Integer isActive);
}