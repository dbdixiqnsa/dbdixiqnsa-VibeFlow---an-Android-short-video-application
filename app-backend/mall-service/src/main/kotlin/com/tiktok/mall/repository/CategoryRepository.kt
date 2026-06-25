package com.tiktok.mall.repository

import com.tiktok.mall.entity.Category
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

/**
 * 商品分类数据访问层
 */
@Repository
interface CategoryRepository : JpaRepository<Category, Long> {

    /**
     * 根据店铺ID获取所有分类，按排序顺序排列
     */
    fun findByStoreIdOrderBySortOrder(storeId: Long): List<Category>

    /**
     * 根据店铺ID获取活跃的分类，按排序顺序排列
     */
    fun findByStoreIdAndIsActiveOrderBySortOrder(storeId: Long, isActive: Boolean = true): List<Category>

    /**
     * 获取所有活跃的分类，按排序顺序排列
     */
    fun findByIsActiveOrderBySortOrder(isActive: Boolean = true): List<Category>

    /**
     * 根据分类名称查找分类（用于验证唯一性）
     */
    fun findByStoreIdAndName(storeId: Long, name: String): Category?

    /**
     * 获取所有活跃的分类（用于随机选择）
     */
    fun findAllByIsActive(isActive: Boolean = true): List<Category>
}