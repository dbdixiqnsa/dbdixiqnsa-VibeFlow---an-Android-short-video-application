package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkProductCategories;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 管理员分配的商品种类表 Repository
 */
@Repository
public interface BkProductCategoriesRepository extends JpaRepository<BkProductCategories, Long>, JpaSpecificationExecutor<BkProductCategories> {

    /**
     * 根据分类名称查找分类
     */
    Optional<BkProductCategories> findByName(String name);

    /**
     * 查找所有启用的分类
     */
    List<BkProductCategories> findByIsActiveOrderByCreatedAtDesc(Integer isActive);

    /**
     * 检查分类名称是否重复
     */
    boolean existsByName(String name);

    /**
     * 检查分类名称是否重复（排除指定ID，用于更新时检查）
     */
    boolean existsByNameAndIdNot(String name, Long id);

    /**
     * 查找创建者创建的所有分类
     */
    List<BkProductCategories> findByCreatedByOrderByCreatedAtDesc(Long createdBy);
}