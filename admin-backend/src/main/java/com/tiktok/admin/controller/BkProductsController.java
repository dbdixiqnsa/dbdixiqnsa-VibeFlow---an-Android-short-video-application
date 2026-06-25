package com.tiktok.admin.controller;

import com.tiktok.admin.service.BkProductsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台商品管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/products")
@RequiredArgsConstructor
public class BkProductsController {

    private final BkProductsService bkProductsService;

    /**
     * 获取商品列表（分页）
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getProducts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer isActive,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortOrder) {

        try {
            Sort.Direction direction = "asc".equalsIgnoreCase(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
            Sort sort = Sort.by(direction, sortBy);
            Pageable pageable = PageRequest.of(page, size, sort);

            Page<Map<String, Object>> productsPage = bkProductsService.getProductsPage(pageable, storeId, keyword, isActive);

            return ResponseEntity.ok(Map.of(
                "data", productsPage.getContent(),
                "total", productsPage.getTotalElements(),
                "page", productsPage.getNumber(),
                "size", productsPage.getSize(),
                "totalPages", productsPage.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get products page", e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取商品列表失败: " + e.getMessage()));
        }
    }

    /**
     * 获取商家下拉列表（用于筛选）
     */
    @GetMapping("/stores")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getStoresForSelect(
            @RequestParam(required = false) String keyword) {

        try {
            List<Map<String, Object>> stores = bkProductsService.getStoresForSelect(keyword);
            return ResponseEntity.ok(stores);

        } catch (Exception e) {
            log.error("Failed to get stores for select", e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取商家列表失败: " + e.getMessage()));
        }
    }

    /**
     * 获取商品详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getProductDetail(@PathVariable Long id) {
        try {
            Map<String, Object> product = bkProductsService.getProductDetail(id);
            // 同时获取商品图片
            List<Map<String, Object>> images = bkProductsService.getProductImages(id);
            product.put("images", images);
            return ResponseEntity.ok(product);

        } catch (Exception e) {
            log.error("Failed to get product detail: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取商品详情失败: " + e.getMessage()));
        }
    }

    /**
     * 获取商品图片列表
     */
    @GetMapping("/{id}/images")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getProductImages(@PathVariable Long id) {
        try {
            List<Map<String, Object>> images = bkProductsService.getProductImages(id);
            return ResponseEntity.ok(images);

        } catch (Exception e) {
            log.error("Failed to get product images: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取商品图片失败: " + e.getMessage()));
        }
    }

    /**
     * 更新商品状态（上架/下架）
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> updateProductStatus(
            @PathVariable Long id,
            @RequestBody UpdateProductStatusRequest request) {

        try {
            Map<String, Object> product = bkProductsService.updateProductStatus(id, request.getIsActive());
            return ResponseEntity.ok(Map.of(
                "message", request.getIsActive() == 1 ? "商品上架成功" : "商品下架成功",
                "data", product
            ));

        } catch (Exception e) {
            log.error("Failed to update product status: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "更新商品状态失败: " + e.getMessage()));
        }
    }

    /**
     * 更新商品状态请求DTO
     */
    public static class UpdateProductStatusRequest {
        private Integer isActive;

        public Integer getIsActive() {
            return isActive;
        }

        public void setIsActive(Integer isActive) {
            this.isActive = isActive;
        }
    }
}
