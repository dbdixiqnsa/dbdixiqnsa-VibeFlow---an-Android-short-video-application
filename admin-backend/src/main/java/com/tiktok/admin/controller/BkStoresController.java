package com.tiktok.admin.controller;

import com.tiktok.admin.entity.BkAdminUsers;
import com.tiktok.admin.repository.BkAdminUsersRepository;
import com.tiktok.admin.service.BkStoresService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
 * 后台商家管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/stores")
@RequiredArgsConstructor
public class BkStoresController {

    private final BkStoresService bkStoresService;
    private final BkAdminUsersRepository bkAdminUsersRepository;

    /**
     * 获取商家列表（分页）
     */
    @GetMapping
    @PreAuthorize("hasAuthority('merchant.view')")
    public ResponseEntity<?> getStores(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "created_at") String sortBy,
            @RequestParam(defaultValue = "desc") String sortOrder) {

        try {
            // 构建排序
            Sort.Direction direction = "asc".equalsIgnoreCase(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
            Sort sort;

            switch (sortBy.toLowerCase()) {
                case "revenue":
                    sort = Sort.by(direction, "revenue");
                    break;
                case "created_at":
                default:
                    sort = Sort.by(direction, "createdAt");
                    break;
            }

            Pageable pageable = PageRequest.of(page, size, sort);
            Page<Map<String, Object>> storesPage = bkStoresService.getStoresPage(pageable, keyword, status);

            // 格式化响应
            List<Map<String, Object>> stores = storesPage.getContent().stream()
                .map(this::formatStoreData)
                .collect(Collectors.toList());

            return ResponseEntity.ok(Map.of(
                "stores", stores,
                "total", storesPage.getTotalElements(),
                "page", storesPage.getNumber(),
                "size", storesPage.getSize(),
                "totalPages", storesPage.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get stores page", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取商家列表失败"));
        }
    }

    /**
     * 获取商家详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('merchant.view')")
    public ResponseEntity<?> getStoreDetail(@PathVariable Long id) {
        try {
            Map<String, Object> storeDetail = bkStoresService.getStoreDetail(id);
            if (storeDetail == null) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(formatStoreDetail(storeDetail));

        } catch (Exception e) {
            log.error("Failed to get store detail: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取商家详情失败"));
        }
    }

    /**
     * 更新商家状态
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('merchant.suspend')")
    public ResponseEntity<?> updateStoreStatus(
            @PathVariable Long id,
            @RequestBody UpdateStoreStatusRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> store = bkStoresService.updateStoreStatus(id, request.getStatus(), currentUserId);

            return ResponseEntity.ok(Map.of(
                "message", getStatusMessage(request.getStatus()),
                "store", formatStoreData(store)
            ));

        } catch (Exception e) {
            log.error("Failed to update store status: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 批量更新商家状态
     */
    @PatchMapping("/batch/status")
    @PreAuthorize("hasAuthority('merchant.suspend')")
    public ResponseEntity<?> batchUpdateStoreStatus(@RequestBody BatchUpdateStatusRequest request) {
        try {
            Long currentUserId = getCurrentUserId();
            int updatedCount = bkStoresService.batchUpdateStoreStatus(request.getIds(), request.getStatus(), currentUserId);

            return ResponseEntity.ok(Map.of(
                "message", String.format("成功更新 %d 个商家状态", updatedCount),
                "updatedCount", updatedCount
            ));

        } catch (Exception e) {
            log.error("Failed to batch update store status", e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 获取商家营业额统计
     */
    @GetMapping("/{id}/revenue-stats")
    @PreAuthorize("hasAuthority('merchant.view')")
    public ResponseEntity<?> getStoreRevenueStats(
            @PathVariable Long id,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        try {
            Map<String, Object> stats = bkStoresService.getStoreRevenueStats(id, startDate, endDate);
            return ResponseEntity.ok(stats);

        } catch (Exception e) {
            log.error("Failed to get store revenue stats: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 格式化商家数据
     */
    private Map<String, Object> formatStoreData(Map<String, Object> store) {
        Map<String, Object> formatted = new HashMap<>(store);

        // 处理状态字段
        Object status = store.get("status");
        if (status != null) {
            formatted.put("status", status.toString());
        }

        // 处理时间字段
        Object createdAt = store.get("createdAt");
        if (createdAt != null) {
            formatted.put("createdAt", createdAt.toString());
        }

        Object updatedAt = store.get("updatedAt");
        if (updatedAt != null) {
            formatted.put("updatedAt", updatedAt.toString());
        }

        return formatted;
    }

    /**
     * 格式化商家详情数据
     */
    private Map<String, Object> formatStoreDetail(Map<String, Object> storeDetail) {
        Map<String, Object> formatted = formatStoreData(storeDetail);

        // 处理用户相关信息
        Object user = storeDetail.get("user");
        if (user instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> userMap = (Map<String, Object>) user;
            formatted.put("user", userMap);
        }

        return formatted;
    }

    /**
     * 获取状态变更消息
     */
    private String getStatusMessage(String status) {
        switch (status.toUpperCase()) {
            case "ACTIVE":
                return "恢复营业成功";
            case "SUSPENDED":
                return "暂停营业成功";
            case "CLOSED":
                return "关闭店铺成功";
            default:
                return "状态更新成功";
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
                    .map(BkAdminUsers::getId)
                    .orElse(1L); // 默认返回超级管理员ID
            }
        }
        throw new RuntimeException("无法获取当前用户信息");
    }

    /**
     * 更新商家状态请求DTO
     */
    public static class UpdateStoreStatusRequest {
        private String status;

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
    }

    /**
     * 批量更新状态请求DTO
     */
    public static class BatchUpdateStatusRequest {
        private List<Long> ids;
        private String status;

        public List<Long> getIds() { return ids; }
        public void setIds(List<Long> ids) { this.ids = ids; }

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
    }
}