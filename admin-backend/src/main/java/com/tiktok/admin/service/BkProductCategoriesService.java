package com.tiktok.admin.service;

import com.tiktok.admin.entity.BkProductCategories;
import com.tiktok.admin.entity.StoreBkCategoryMapping;
import com.tiktok.admin.repository.BkProductCategoriesRepository;
import com.tiktok.admin.repository.StoreBkCategoryMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static java.time.LocalDateTime.now;

/**
 * 管理员分配的商品种类表服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BkProductCategoriesService {

    private final BkProductCategoriesRepository bkProductCategoriesRepository;
    private final StoreBkCategoryMappingRepository storeBkCategoryMappingRepository;

    /**
     * 获取所有启用的分类（树形结构）
     */
    public List<BkProductCategories> getAllActiveCategories() {
        return bkProductCategoriesRepository.findByIsActiveOrderByCreatedAtDesc(1);
    }

    /**
     * 分页获取分类
     */
    public Page<BkProductCategories> getCategories(Pageable pageable) {
        return bkProductCategoriesRepository.findAll(pageable);
    }

    /**
     * 根据ID获取分类
     */
    public Optional<BkProductCategories> getCategoryById(Long id) {
        return bkProductCategoriesRepository.findById(id);
    }

    /**
     * 创建分类
     */
    @Transactional
    public BkProductCategories createCategory(String name, String description, Long createdBy) {
        // 检查分类名称是否重复
        if (bkProductCategoriesRepository.existsByName(name)) {
            throw new RuntimeException("分类名称已存在: " + name);
        }

        LocalDateTime now = LocalDateTime.now();
        BkProductCategories category = new BkProductCategories();
        category.setName(name);
        category.setDescription(description);
        category.setIsActive(1);
        category.setCreatedBy(createdBy);
        category.setUpdatedBy(createdBy);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);

        BkProductCategories savedCategory = bkProductCategoriesRepository.save(category);
        log.info("创建管理员分类: {} (ID: {})", name, savedCategory.getId());
        return savedCategory;
    }

    /**
     * 更新分类
     */
    @Transactional
    public BkProductCategories updateCategory(Long id, String name, String description, Long updatedBy) {
        Optional<BkProductCategories> categoryOpt = bkProductCategoriesRepository.findById(id);
        if (categoryOpt.isEmpty()) {
            throw new RuntimeException("分类不存在: " + id);
        }

        BkProductCategories category = categoryOpt.get();

        // 检查分类名称是否重复（排除自己）
        if (name != null && !name.equals(category.getName())) {
            if (bkProductCategoriesRepository.existsByNameAndIdNot(name, id)) {
                throw new RuntimeException("分类名称已存在: " + name);
            }
            category.setName(name);
        }

        // 处理描述字段：null表示清除描述，空字符串或其他值表示设置描述
        category.setDescription(description);
        category.setUpdatedBy(updatedBy);
        category.setUpdatedAt(LocalDateTime.now());

        BkProductCategories savedCategory = bkProductCategoriesRepository.save(category);
        log.info("更新管理员分类: id={}", id);
        return savedCategory;
    }

    /**
     * 删除分类
     */
    @Transactional
    public void deleteCategory(Long id) {
        Optional<BkProductCategories> categoryOpt = bkProductCategoriesRepository.findById(id);
        if (categoryOpt.isEmpty()) {
            throw new RuntimeException("分类不存在: " + id);
        }

        BkProductCategories category = categoryOpt.get();

        // 检查是否有店铺在使用此分类
        long usageCount = storeBkCategoryMappingRepository.countByBkCategoryIdAndIsActive(id, 1);
        if (usageCount > 0) {
            throw new RuntimeException("该分类正在被" + usageCount + "个店铺使用，不能删除");
        }

        bkProductCategoriesRepository.deleteById(id);
        log.info("删除管理员分类: id={}", id);
    }

    /**
     * 启用/禁用分类
     */
    @Transactional
    public BkProductCategories toggleCategoryStatus(Long id, Integer isActive, Long updatedBy) {
        Optional<BkProductCategories> categoryOpt = bkProductCategoriesRepository.findById(id);
        if (categoryOpt.isEmpty()) {
            throw new RuntimeException("分类不存在: " + id);
        }

        BkProductCategories category = categoryOpt.get();
        category.setIsActive(isActive);
        category.setUpdatedBy(updatedBy);
        category.setUpdatedAt(LocalDateTime.now());

        BkProductCategories savedCategory = bkProductCategoriesRepository.save(category);
        log.info("{}管理员分类: id={}, status={}", isActive == 1 ? "启用" : "禁用", id, isActive);
        return savedCategory;
    }


    /**
     * 获取分类的使用统计
     */
    public long getCategoryUsageCount(Long categoryId) {
        return storeBkCategoryMappingRepository.countByBkCategoryIdAndIsActive(categoryId, 1);
    }

    /**
     * 批量获取多个分类的使用统计
     * 返回 categoryId -> count 的映射
     */
    public java.util.Map<Long, Long> getCategoryUsageCountBatch(List<Long> categoryIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            return new java.util.HashMap<>();
        }

        List<Object[]> results = storeBkCategoryMappingRepository.countByBkCategoryIdsGrouped(categoryIds);
        java.util.Map<Long, Long> usageMap = new java.util.HashMap<>();

        // 初始化所有分类的计数为0
        for (Long categoryId : categoryIds) {
            usageMap.put(categoryId, 0L);
        }

        // 填充实际计数
        for (Object[] row : results) {
            Long categoryId = (Long) row[0];
            Long count = (Long) row[1];
            usageMap.put(categoryId, count);
        }

        return usageMap;
    }

}