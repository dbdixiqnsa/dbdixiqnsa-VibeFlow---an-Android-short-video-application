package com.tiktok.admin.service.impl;

import com.tiktok.admin.entity.Products;
import com.tiktok.admin.entity.ProductImages;
import com.tiktok.admin.entity.Stores;
import com.tiktok.admin.repository.ProductsRepository;
import com.tiktok.admin.repository.ProductImagesRepository;
import com.tiktok.admin.repository.StoresRepository;
import com.tiktok.admin.service.BkProductsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import java.util.*;

/**
 * 后台商品管理服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BkProductsServiceImpl implements BkProductsService {

    private final ProductsRepository productsRepository;
    private final StoresRepository storesRepository;
    private final ProductImagesRepository productImagesRepository;

    @Override
    public Page<Map<String, Object>> getProductsPage(Pageable pageable, Long storeId, String keyword, Integer isActive) {
        Specification<Products> spec = buildSpecification(storeId, keyword, isActive);
        Page<Products> productsPage = productsRepository.findAll(spec, pageable);

        List<Map<String, Object>> content = productsPage.getContent().stream()
            .map(this::convertToMap)
            .collect(ArrayList::new, (list, item) -> list.add(item), ArrayList::addAll);

        return new PageImpl<>(content, pageable, productsPage.getTotalElements());
    }

    @Override
    public List<Map<String, Object>> getStoresForSelect(String keyword) {
        Specification<Stores> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 只查询正常营业的商家
            predicates.add(cb.equal(root.get("status"), Stores.Status.ACTIVE));

            if (keyword != null && !keyword.trim().isEmpty()) {
                predicates.add(cb.like(root.get("name"), "%" + keyword.trim() + "%"));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        List<Stores> stores = storesRepository.findAll(spec, Pageable.unpaged()).getContent();

        return stores.stream()
            .map(store -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", store.getId());
                item.put("name", store.getName());
                return item;
            })
            .collect(java.util.stream.Collectors.toList());
    }

    @Override
    public Map<String, Object> getProductDetail(Long productId) {
        Products product = productsRepository.findById(productId)
            .orElseThrow(() -> new RuntimeException("商品不存在"));

        Map<String, Object> result = convertToMap(product);

        // 填充商家信息
        if (product.getStoreId() != null) {
            storesRepository.findById(product.getStoreId()).ifPresent(store -> {
                Map<String, Object> storeInfo = new HashMap<>();
                storeInfo.put("id", store.getId());
                storeInfo.put("name", store.getName());
                result.put("store", storeInfo);
            });
        }

        return result;
    }

    @Override
    public Map<String, Object> updateProductStatus(Long productId, Integer isActive) {
        Products product = productsRepository.findById(productId)
            .orElseThrow(() -> new RuntimeException("商品不存在"));

        product.setIsActive(isActive);
        Products saved = productsRepository.save(product);

        return convertToMap(saved);
    }

    /**
     * 获取商品图片列表
     */
    @Override
    public List<Map<String, Object>> getProductImages(Long productId) {
        List<ProductImages> images = productImagesRepository.findByProductIdOrderBySortOrderAsc(productId);
        return images.stream()
            .map(img -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", img.getId());
                item.put("url", img.getUrl());
                item.put("sortOrder", img.getSortOrder());
                return item;
            })
            .collect(java.util.stream.Collectors.toList());
    }

    /**
     * 构建查询条件
     */
    private Specification<Products> buildSpecification(Long storeId, String keyword, Integer isActive) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 只查询未删除的商品
            predicates.add(cb.equal(root.get("isDeleted"), 0));

            if (storeId != null) {
                predicates.add(cb.equal(root.get("storeId"), storeId));
            }

            if (keyword != null && !keyword.trim().isEmpty()) {
                predicates.add(cb.like(root.get("title"), "%" + keyword.trim() + "%"));
            }

            if (isActive != null) {
                predicates.add(cb.equal(root.get("isActive"), isActive));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 转换为Map格式
     */
    private Map<String, Object> convertToMap(Products product) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", product.getId());
        map.put("storeId", product.getStoreId());
        map.put("title", product.getTitle());
        map.put("subtitle", product.getSubtitle());
        map.put("description", product.getDescription());
        map.put("brand", product.getBrand());
        map.put("categoryId", product.getCategoryId());
        map.put("categoryType", product.getCategoryType());
        map.put("basePrice", product.getBasePrice());
        map.put("sales", product.getSales());
        map.put("isActive", product.getIsActive());
        map.put("isDeleted", product.getIsDeleted());
        map.put("createdAt", product.getCreatedAt());
        map.put("updatedAt", product.getUpdatedAt());

        // 填充商家名称
        if (product.getStoreId() != null) {
            storesRepository.findById(product.getStoreId()).ifPresent(store -> {
                map.put("storeName", store.getName());
            });
        }

        // 填充商品图片（列表显示第一张）
        List<ProductImages> images = productImagesRepository.findByProductIdOrderBySortOrderAsc(product.getId());
        if (!images.isEmpty()) {
            map.put("imageUrl", images.get(0).getUrl());
            map.put("images", images.stream().map(img -> {
                Map<String, Object> imgMap = new HashMap<>();
                imgMap.put("id", img.getId());
                imgMap.put("url", img.getUrl());
                imgMap.put("sortOrder", img.getSortOrder());
                return imgMap;
            }).collect(java.util.stream.Collectors.toList()));
        } else {
            map.put("imageUrl", null);
            map.put("images", new ArrayList<>());
        }

        return map;
    }
}
