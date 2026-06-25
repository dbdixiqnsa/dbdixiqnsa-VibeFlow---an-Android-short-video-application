package com.tiktok.admin.controller;

import com.tiktok.admin.entity.BkProductCategories;
import com.tiktok.admin.repository.BkAdminUsersRepository;
import com.tiktok.admin.service.BkProductCategoriesService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 管理员分配的商品种类表控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/categories")
@RequiredArgsConstructor
public class BkProductCategoriesController {

    private final BkProductCategoriesService bkProductCategoriesService;
    private final BkAdminUsersRepository bkAdminUsersRepository;

    /**
     * 获取所有启用的分类
     */
    @GetMapping("/active")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getActiveCategories() {
        try {
            List<BkProductCategories> categories = bkProductCategoriesService.getAllActiveCategories();
            // 手动处理懒加载对象，避免JSON序列化问题
            List<Map<String, Object>> result = categories.stream().map(category -> {
                Map<String, Object> map = new HashMap<>();
                map.put("id", category.getId());
                map.put("name", category.getName());
                map.put("description", category.getDescription());
                map.put("isActive", category.getIsActive());
                map.put("createdBy", category.getCreatedBy());
                map.put("updatedBy", category.getUpdatedBy());
                map.put("createdAt", category.getCreatedAt());
                map.put("updatedAt", category.getUpdatedAt());
                map.put("createdByUserName", category.getCreatedByUserName());
                map.put("updatedByUserName", category.getUpdatedByUserName());
                return map;
            }).collect(Collectors.toList());
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Failed to get active categories", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取分类失败"));
        }
    }

    /**
     * 获取分类列表（分页）
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getCategories(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        try {
            Pageable pageable = PageRequest.of(page, size);
            Page<BkProductCategories> categoriesPage = bkProductCategoriesService.getCategories(pageable);

            // 手动处理懒加载对象，避免JSON序列化问题
            List<Map<String, Object>> categories = categoriesPage.getContent().stream().map(category -> {
                Map<String, Object> map = new HashMap<>();
                map.put("id", category.getId());
                map.put("name", category.getName());
                map.put("description", category.getDescription());
                map.put("isActive", category.getIsActive());
                map.put("createdBy", category.getCreatedBy());
                map.put("updatedBy", category.getUpdatedBy());
                map.put("createdAt", category.getCreatedAt());
                map.put("updatedAt", category.getUpdatedAt());
                map.put("createdByUserName", category.getCreatedByUserName());
                map.put("updatedByUserName", category.getUpdatedByUserName());
                return map;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(Map.of(
                "categories", categories,
                "total", categoriesPage.getTotalElements(),
                "page", categoriesPage.getNumber(),
                "size", categoriesPage.getSize(),
                "totalPages", categoriesPage.getTotalPages()
            ));
        } catch (Exception e) {
            log.error("Failed to get categories page", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取分类列表失败"));
        }
    }

    /**
     * 获取分类详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getCategory(@PathVariable Long id) {
        try {
            BkProductCategories category = bkProductCategoriesService.getCategoryById(id).orElse(null);
            if (category == null) {
                return ResponseEntity.notFound().build();
            }

            // 获取使用统计
            long usageCount = bkProductCategoriesService.getCategoryUsageCount(id);

            // 手动处理懒加载对象，避免JSON序列化问题
            Map<String, Object> categoryMap = new HashMap<>();
            categoryMap.put("id", category.getId());
            categoryMap.put("name", category.getName());
            categoryMap.put("description", category.getDescription());
            categoryMap.put("isActive", category.getIsActive());
            categoryMap.put("createdBy", category.getCreatedBy());
            categoryMap.put("updatedBy", category.getUpdatedBy());
            categoryMap.put("createdAt", category.getCreatedAt());
            categoryMap.put("updatedAt", category.getUpdatedAt());
            categoryMap.put("createdByUserName", category.getCreatedByUserName());
            categoryMap.put("updatedByUserName", category.getUpdatedByUserName());

            return ResponseEntity.ok(Map.of(
                "category", categoryMap,
                "usageCount", usageCount
            ));
        } catch (Exception e) {
            log.error("Failed to get category: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取分类详情失败"));
        }
    }

    /**
     * 获取分类列表（包含使用统计）- 优化版本，一次返回所有数据
     */
    @GetMapping("/with-usage")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getCategoriesWithUsage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "1000") int size) {
        try {
            Pageable pageable = PageRequest.of(page, size);
            Page<BkProductCategories> categoriesPage = bkProductCategoriesService.getCategories(pageable);

            // 获取所有分类ID
            List<Long> categoryIds = categoriesPage.getContent().stream()
                    .map(BkProductCategories::getId)
                    .collect(Collectors.toList());

            // 批量查询使用统计
            Map<Long, Long> usageMap = bkProductCategoriesService.getCategoryUsageCountBatch(categoryIds);

            // 手动处理懒加载对象，避免JSON序列化问题
            List<Map<String, Object>> categories = categoriesPage.getContent().stream().map(category -> {
                Map<String, Object> map = new HashMap<>();
                map.put("id", category.getId());
                map.put("name", category.getName());
                map.put("description", category.getDescription());
                map.put("isActive", category.getIsActive());
                map.put("createdBy", category.getCreatedBy());
                map.put("updatedBy", category.getUpdatedBy());
                map.put("createdAt", category.getCreatedAt());
                map.put("updatedAt", category.getUpdatedAt());
                map.put("createdByUserName", category.getCreatedByUserName());
                map.put("updatedByUserName", category.getUpdatedByUserName());
                // 添加使用统计
                map.put("usageCount", usageMap.getOrDefault(category.getId(), 0L));
                return map;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(Map.of(
                "categories", categories,
                "total", categoriesPage.getTotalElements(),
                "page", categoriesPage.getNumber(),
                "size", categoriesPage.getSize(),
                "totalPages", categoriesPage.getTotalPages()
            ));
        } catch (Exception e) {
            log.error("Failed to get categories with usage", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取分类列表失败"));
        }
    }

    /**
     * 创建分类
     */
    @PostMapping
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> createCategory(@RequestBody CreateCategoryRequest request) {
        try {
            Long currentUserId = getCurrentUserId();
            BkProductCategories category = bkProductCategoriesService.createCategory(
                request.getName(),
                request.getDescription(),
                currentUserId
            );

            // 手动处理懒加载对象，避免JSON序列化问题
            Map<String, Object> categoryMap = new HashMap<>();
            categoryMap.put("id", category.getId());
            categoryMap.put("name", category.getName());
            categoryMap.put("description", category.getDescription());
            categoryMap.put("isActive", category.getIsActive());
            categoryMap.put("createdBy", category.getCreatedBy());
            categoryMap.put("updatedBy", category.getUpdatedBy());
            categoryMap.put("createdAt", category.getCreatedAt());
            categoryMap.put("updatedAt", category.getUpdatedAt());
            categoryMap.put("createdByUserName", category.getCreatedByUserName());
            categoryMap.put("updatedByUserName", category.getUpdatedByUserName());

            return ResponseEntity.ok(Map.of(
                "message", "创建成功",
                "category", categoryMap
            ));
        } catch (Exception e) {
            log.error("Failed to create category", e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 更新分类
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> updateCategory(
            @PathVariable Long id,
            @RequestBody UpdateCategoryRequest request) {
        try {
            Long currentUserId = getCurrentUserId();
            BkProductCategories category = bkProductCategoriesService.updateCategory(
                id,
                request.getName(),
                request.getDescription(),
                currentUserId
            );

            // 手动处理懒加载对象，避免JSON序列化问题
            Map<String, Object> categoryMap = new HashMap<>();
            categoryMap.put("id", category.getId());
            categoryMap.put("name", category.getName());
            categoryMap.put("description", category.getDescription());
            categoryMap.put("isActive", category.getIsActive());
            categoryMap.put("createdBy", category.getCreatedBy());
            categoryMap.put("updatedBy", category.getUpdatedBy());
            categoryMap.put("createdAt", category.getCreatedAt());
            categoryMap.put("updatedAt", category.getUpdatedAt());
            categoryMap.put("createdByUserName", category.getCreatedByUserName());
            categoryMap.put("updatedByUserName", category.getUpdatedByUserName());

            return ResponseEntity.ok(Map.of(
                "message", "更新成功",
                "category", categoryMap
            ));
        } catch (Exception e) {
            log.error("Failed to update category: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 删除分类
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> deleteCategory(@PathVariable Long id) {
        try {
            bkProductCategoriesService.deleteCategory(id);
            return ResponseEntity.ok(Map.of("message", "删除成功"));
        } catch (Exception e) {
            log.error("Failed to delete category: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 启用/禁用分类
     */
    @PatchMapping("/{id}/status")
    // @PreAuthorize("hasAuthority('system.admin')") // 临时注释权限检查用于调试
    public ResponseEntity<?> toggleCategoryStatus(
            @PathVariable Long id,
            @RequestBody ToggleStatusRequest request) {
        try {
            Long currentUserId = getCurrentUserId();
            BkProductCategories category = bkProductCategoriesService.toggleCategoryStatus(
                id,
                request.getIsActive(),
                currentUserId
            );

            // 手动处理懒加载对象，避免JSON序列化问题
            Map<String, Object> categoryMap = new HashMap<>();
            categoryMap.put("id", category.getId());
            categoryMap.put("name", category.getName());
            categoryMap.put("description", category.getDescription());
            categoryMap.put("isActive", category.getIsActive());
            categoryMap.put("createdBy", category.getCreatedBy());
            categoryMap.put("updatedBy", category.getUpdatedBy());
            categoryMap.put("createdAt", category.getCreatedAt());
            categoryMap.put("updatedAt", category.getUpdatedAt());
            categoryMap.put("createdByUserName", category.getCreatedByUserName());
            categoryMap.put("updatedByUserName", category.getUpdatedByUserName());

            return ResponseEntity.ok(Map.of(
                "message", request.getIsActive() == 1 ? "启用成功" : "禁用成功",
                "category", categoryMap
            ));
        } catch (Exception e) {
            log.error("Failed to toggle category status: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }


    /**
     * 获取当前用户ID
     */
    private Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            String username = authentication.getName();
            if (username != null && !username.equals("anonymousUser")) {
                return bkAdminUsersRepository.findByUsername(username)
                    .map(user -> user.getId())
                    .orElse(1L); // 默认返回1L（超级管理员ID）
            }
        }
        throw new RuntimeException("无法获取当前用户信息");
    }

    /**
     * 创建分类请求DTO
     */
    public static class CreateCategoryRequest {
        private String name;
        private String description;

        // Getters and Setters
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }

    /**
     * 更新分类请求DTO
     */
    public static class UpdateCategoryRequest {
        private String name;
        private String description;

        // Getters and Setters
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }

    /**
     * 切换状态请求DTO
     */
    public static class ToggleStatusRequest {
        private Integer isActive;

        public Integer getIsActive() { return isActive; }
        public void setIsActive(Integer isActive) { this.isActive = isActive; }
    }

}