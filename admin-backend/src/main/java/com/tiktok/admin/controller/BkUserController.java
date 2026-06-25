package com.tiktok.admin.controller;

import com.tiktok.admin.entity.BkUser;
import com.tiktok.admin.service.BkUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

/**
 * 后台用户管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/bk-users")
@RequiredArgsConstructor
public class BkUserController {

    private final BkUserService bkUserService;

    /**
     * 获取用户列表
     */
    @GetMapping
    public ResponseEntity<?> getBkUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer isVerified,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {

        Sort sort = Sort.by(sortBy);
        if ("desc".equalsIgnoreCase(sortDir)) {
            sort = sort.descending();
        } else {
            sort = sort.ascending();
        }

        Pageable pageable = PageRequest.of(page, size, sort);
        Page<BkUser> bkUsers = bkUserService.findUsers(pageable, role, status, isVerified);

        Map<String, Object> response = Map.of(
            "content", bkUsers.getContent(),
            "totalElements", bkUsers.getTotalElements(),
            "totalPages", bkUsers.getTotalPages(),
            "currentPage", page,
            "size", size
        );

        return ResponseEntity.ok(response);
    }

    /**
     * 获取用户详情
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getBkUser(@PathVariable Long id) {
        // 优先查询普通用户信息
        Optional<Map<String, Object>> regularUser = bkUserService.findRegularUserById(id);
        if (regularUser.isPresent()) {
            return ResponseEntity.ok(regularUser.get());
        }

        // 如果没有找到普通用户，尝试查询后台用户
        return bkUserService.findByUserId(id)
                .map(user -> ResponseEntity.ok(user))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 更新用户状态
     */
    @PatchMapping("/{userId}/status")
    public ResponseEntity<?> updateUserStatus(
            @PathVariable Long userId,
            @RequestBody Map<String, Integer> request) {

        Integer status = request.get("status");
        if (status == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "状态不能为空"));
        }

        bkUserService.updateUserStatus(userId, status);
        return ResponseEntity.ok(Map.of("message", "用户状态更新成功"));
    }

    /**
     * 更新用户角色
     */
    @PatchMapping("/{userId}/role")
    public ResponseEntity<?> updateUserRole(
            @PathVariable Long userId,
            @RequestBody Map<String, String> request) {

        String role = request.get("role");
        if (role == null || role.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "角色不能为空"));
        }

        bkUserService.updateUserRole(userId, role);
        return ResponseEntity.ok(Map.of("message", "用户角色更新成功"));
    }

    /**
     * 更新用户等级
     */
    @PatchMapping("/{userId}/level")
    public ResponseEntity<?> updateUserLevel(
            @PathVariable Long userId,
            @RequestBody Map<String, Object> request) {

        Integer level = (Integer) request.get("level");
        Long experience = request.get("experience") != null ?
                         Long.valueOf(request.get("experience").toString()) : null;

        if (level == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "等级不能为空"));
        }

        if (experience == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "经验值不能为空"));
        }

        bkUserService.updateLevelAndExperience(userId, level, experience);
        return ResponseEntity.ok(Map.of("message", "用户等级更新成功"));
    }

    /**
     * 更新实名认证状态
     */
    @PatchMapping("/{userId}/verification")
    public ResponseEntity<?> updateVerificationStatus(
            @PathVariable Long userId,
            @RequestBody Map<String, Boolean> request) {

        Boolean isVerified = request.get("isVerified");
        if (isVerified == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "认证状态不能为空"));
        }

        bkUserService.updateVerificationStatus(userId, isVerified);
        return ResponseEntity.ok(Map.of("message", "实名认证状态更新成功"));
    }

    /**
     * 获取用户统计信息
     */
    @GetMapping("/stats")
    public ResponseEntity<?> getUserStats() {
        BkUserService.UserStats stats = bkUserService.getUserStats();
        return ResponseEntity.ok(Map.of(
            "totalUsers", stats.totalUsers,
            "verifiedUsers", stats.verifiedUsers,
            "activeUsers", stats.activeUsers,
            "vipUsers", stats.vipUsers,
            "creatorUsers", stats.creatorUsers,
            "merchantUsers", stats.merchantUsers
        ));
    }
}