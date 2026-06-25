package com.tiktok.admin.repository;

import com.tiktok.admin.entity.StoreBkCategoryMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 店铺选择管理员分类的映射表 Repository
 */
@Repository
public interface StoreBkCategoryMappingRepository extends JpaRepository<StoreBkCategoryMapping, Long>, JpaSpecificationExecutor<StoreBkCategoryMapping> {

    /**
     * 根据店铺ID查找映射关系
     */
    List<StoreBkCategoryMapping> findByStoreIdOrderBySortOrderAsc(Long storeId);

    /**
     * 根据管理员分类ID查找映射关系
     */
    List<StoreBkCategoryMapping> findByBkCategoryIdOrderBySortOrderAsc(Long bkCategoryId);

    /**
     * 根据店铺ID和管理员分类ID查找映射关系
     */
    Optional<StoreBkCategoryMapping> findByStoreIdAndBkCategoryId(Long storeId, Long bkCategoryId);

    /**
     * 查找店铺启用的映射关系
     */
    List<StoreBkCategoryMapping> findByStoreIdAndIsActiveOrderBySortOrderAsc(Long storeId, Integer isActive);

    /**
     * 检查店铺是否已经选择某个管理员分类
     */
    boolean existsByStoreIdAndBkCategoryId(Long storeId, Long bkCategoryId);

    /**
     * 统计某个管理员分类被多少店铺使用
     */
    long countByBkCategoryIdAndIsActive(Long bkCategoryId, Integer isActive);

    /**
     * 查找某个管理员分类的所有店铺映射（用于统计）
     */
    @Query("SELECT m FROM StoreBkCategoryMapping m WHERE m.bkCategoryId = :bkCategoryId AND m.isActive = 1")
    List<StoreBkCategoryMapping> findActiveMappingsByBkCategoryId(@Param("bkCategoryId") Long bkCategoryId);

    /**
     * 获取店铺选择的分类ID列表
     */
    @Query("SELECT m.bkCategoryId FROM StoreBkCategoryMapping m WHERE m.storeId = :storeId AND m.isActive = 1")
    List<Long> findBkCategoryIdsByStoreId(@Param("storeId") Long storeId);

    /**
     * 批量统计多个分类的使用数量（返回 categoryId -> count 映射）
     * 只统计 is_active = 1 的店铺
     */
    @Query("SELECT m.bkCategoryId, COUNT(m) FROM StoreBkCategoryMapping m " +
           "WHERE m.bkCategoryId IN :categoryIds AND m.isActive = 1 " +
           "GROUP BY m.bkCategoryId")
    List<Object[]> countByBkCategoryIdsGrouped(@Param("categoryIds") List<Long> categoryIds);
}