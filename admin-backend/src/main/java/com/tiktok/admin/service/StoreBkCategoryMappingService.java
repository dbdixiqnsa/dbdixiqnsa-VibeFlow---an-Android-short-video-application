package com.tiktok.admin.service;

import com.tiktok.admin.entity.StoreBkCategoryMapping;
import com.tiktok.admin.repository.StoreBkCategoryMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 店铺选择管理员分类的映射表服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StoreBkCategoryMappingService {

    private final StoreBkCategoryMappingRepository storeBkCategoryMappingRepository;

    /**
     * 获取店铺选择的分类映射
     */
    public List<StoreBkCategoryMapping> getMappingsByStoreId(Long storeId) {
        return storeBkCategoryMappingRepository.findByStoreIdOrderBySortOrderAsc(storeId);
    }

    /**
     * 获取店铺启用的分类映射
     */
    public List<StoreBkCategoryMapping> getActiveMappingsByStoreId(Long storeId) {
        return storeBkCategoryMappingRepository.findByStoreIdAndIsActiveOrderBySortOrderAsc(storeId, 1);
    }

    /**
     * 分页获取映射记录
     */
    public Page<StoreBkCategoryMapping> getMappings(Pageable pageable) {
        return storeBkCategoryMappingRepository.findAll(pageable);
    }

    /**
     * 店铺选择管理员分类
     */
    @Transactional
    public StoreBkCategoryMapping addCategoryToStore(Long storeId, Long bkCategoryId, String customName, Integer sortOrder) {
        // 检查是否已经选择过
        if (storeBkCategoryMappingRepository.existsByStoreIdAndBkCategoryId(storeId, bkCategoryId)) {
            throw new RuntimeException("该店铺已经选择了此分类");
        }

        StoreBkCategoryMapping mapping = new StoreBkCategoryMapping();
        mapping.setStoreId(storeId);
        mapping.setBkCategoryId(bkCategoryId);
        mapping.setCustomName(customName);
        mapping.setSortOrder(sortOrder != null ? sortOrder : 0);
        mapping.setIsActive(1);

        StoreBkCategoryMapping savedMapping = storeBkCategoryMappingRepository.save(mapping);
        log.info("店铺选择管理员分类: storeId={}, bkCategoryId={}", storeId, bkCategoryId);
        return savedMapping;
    }

    /**
     * 更新店铺的分类映射
     */
    @Transactional
    public StoreBkCategoryMapping updateStoreCategoryMapping(Long mappingId, String customName, Integer sortOrder, Integer isActive) {
        Optional<StoreBkCategoryMapping> mappingOpt = storeBkCategoryMappingRepository.findById(mappingId);
        if (mappingOpt.isEmpty()) {
            throw new RuntimeException("映射记录不存在: " + mappingId);
        }

        StoreBkCategoryMapping mapping = mappingOpt.get();
        if (customName != null) mapping.setCustomName(customName);
        if (sortOrder != null) mapping.setSortOrder(sortOrder);
        if (isActive != null) mapping.setIsActive(isActive);

        StoreBkCategoryMapping savedMapping = storeBkCategoryMappingRepository.save(mapping);
        log.info("更新店铺分类映射: mappingId={}", mappingId);
        return savedMapping;
    }

    /**
     * 移除店铺的分类选择
     */
    @Transactional
    public void removeCategoryFromStore(Long storeId, Long bkCategoryId) {
        Optional<StoreBkCategoryMapping> mappingOpt = storeBkCategoryMappingRepository.findByStoreIdAndBkCategoryId(storeId, bkCategoryId);
        if (mappingOpt.isPresent()) {
            storeBkCategoryMappingRepository.delete(mappingOpt.get());
            log.info("移除店铺分类选择: storeId={}, bkCategoryId={}", storeId, bkCategoryId);
        }
    }

    /**
     * 批量更新店铺分类排序
     */
    @Transactional
    public void updateStoreCategoriesSortOrder(Long storeId, List<Long> mappingIds) {
        for (int i = 0; i < mappingIds.size(); i++) {
            Optional<StoreBkCategoryMapping> mappingOpt = storeBkCategoryMappingRepository.findById(mappingIds.get(i));
            if (mappingOpt.isPresent()) {
                StoreBkCategoryMapping mapping = mappingOpt.get();
                // 确保是该店铺的映射记录
                if (mapping.getStoreId().equals(storeId)) {
                    mapping.setSortOrder(i);
                    storeBkCategoryMappingRepository.save(mapping);
                }
            }
        }
        log.info("批量更新店铺分类排序: storeId={}, count={}", storeId, mappingIds.size());
    }

    /**
     * 启用/禁用店铺分类
     */
    @Transactional
    public StoreBkCategoryMapping toggleStoreCategoryStatus(Long mappingId, Integer isActive) {
        Optional<StoreBkCategoryMapping> mappingOpt = storeBkCategoryMappingRepository.findById(mappingId);
        if (mappingOpt.isEmpty()) {
            throw new RuntimeException("映射记录不存在: " + mappingId);
        }

        StoreBkCategoryMapping mapping = mappingOpt.get();
        mapping.setIsActive(isActive);

        StoreBkCategoryMapping savedMapping = storeBkCategoryMappingRepository.save(mapping);
        log.info("{}店铺分类: mappingId={}, status={}", isActive == 1 ? "启用" : "禁用", mappingId, isActive);
        return savedMapping;
    }

    /**
     * 获取店铺选择的分类ID列表
     */
    public List<Long> getStoreSelectedCategoryIds(Long storeId) {
        return storeBkCategoryMappingRepository.findBkCategoryIdsByStoreId(storeId);
    }

    /**
     * 检查店铺是否选择了某个分类
     */
    public boolean isStoreSelectedCategory(Long storeId, Long bkCategoryId) {
        return storeBkCategoryMappingRepository.existsByStoreIdAndBkCategoryId(storeId, bkCategoryId);
    }
}