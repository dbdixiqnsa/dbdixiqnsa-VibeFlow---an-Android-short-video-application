package com.tiktok.admin.controller;

import com.tiktok.admin.entity.dto.AdminUserDTO;
import com.tiktok.admin.service.AdminUserService;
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

import java.util.List;
import java.util.Map;

/**
 * 管理员用户管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    /**
     * 获取管理员用户列表（分页）
     */
    @GetMapping
    @PreAuthorize("hasAuthority('user.view')")
    public ResponseEntity<?> getAdminUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Integer isActive,
            @RequestParam(required = false) Integer isSuperAdmin) {

        try {
            Pageable pageable = PageRequest.of(page, size);
            Page<AdminUserDTO> users = adminUserService.findAdminUsersWithRoles(pageable, isActive, isSuperAdmin);

            return ResponseEntity.ok(Map.of(
                "users", users.getContent(),
                "total", users.getTotalElements(),
                "page", users.getNumber(),
                "size", users.getSize(),
                "totalPages", users.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get admin users", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取管理员用户列表失败"));
        }
    }

    /**
     * 获取管理员用户详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('user.view')")
    public ResponseEntity<?> getAdminUser(@PathVariable Long id) {
        try {
            AdminUserDTO user = adminUserService.findDTOById(id).orElse(null);
            if (user == null) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(user);

        } catch (Exception e) {
            log.error("Failed to get admin user: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取管理员用户详情失败"));
        }
    }

    /**
     * 更新管理员用户信息
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('user.update')")
    public ResponseEntity<?> updateAdminUser(
            @PathVariable Long id,
            @RequestBody UpdateUserRequest request) {

        try {
            adminUserService.updateAdminUser(id, request.getDisplayName(),
                request.getEmail(), request.getPhone(), request.getIsActive());

            return ResponseEntity.ok(Map.of("message", "更新成功"));

        } catch (Exception e) {
            log.error("Failed to update admin user: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 为用户分配角色
     */
    @PostMapping("/{id}/roles")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> assignRolesToUser(
            @PathVariable Long id,
            @RequestBody AssignRolesRequest request) {

        try {
            // 获取当前操作用户ID
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = authentication.getName();

            adminUserService.assignRolesToUser(id, request.getRoleIds(), getCurrentUserId(currentUsername));

            return ResponseEntity.ok(Map.of("message", "角色分配成功"));

        } catch (Exception e) {
            log.error("Failed to assign roles to user: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 删除管理员用户
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> deleteAdminUser(@PathVariable Long id) {
        try {
            adminUserService.deleteAdminUser(id);
            return ResponseEntity.ok(Map.of("message", "删除成功"));

        } catch (Exception e) {
            log.error("Failed to delete admin user: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 获取管理员用户统计信息
     */
    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('user.view')")
    public ResponseEntity<?> getAdminUserStats() {
        try {
            AdminUserService.AdminUserStats stats = adminUserService.getAdminUserStats();

            return ResponseEntity.ok(Map.of(
                "totalAdminUsers", stats.totalAdminUsers,
                "activeAdminUsers", stats.activeAdminUsers,
                "superAdminUsers", stats.superAdminUsers
            ));

        } catch (Exception e) {
            log.error("Failed to get admin user stats", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取统计信息失败"));
        }
    }

    /**
     * 获取当前用户的ID
     */
    private Long getCurrentUserId(String username) {
        // 这里需要实现根据用户名获取用户ID的逻辑
        // 暂时返回null，实际使用时需要完善
        return null;
    }

    /**
     * 更新用户请求DTO
     */
    public static class UpdateUserRequest {
        private String displayName;
        private String email;
        private String phone;
        private Integer isActive;

        // Getters and Setters
        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }

        public String getPhone() { return phone; }
        public void setPhone(String phone) { this.phone = phone; }

        public Integer getIsActive() { return isActive; }
        public void setIsActive(Integer isActive) { this.isActive = isActive; }
    }

    /**
     * 分配角色请求DTO
     */
    public static class AssignRolesRequest {
        private List<Long> roleIds;

        public List<Long> getRoleIds() { return roleIds; }
        public void setRoleIds(List<Long> roleIds) { this.roleIds = roleIds; }
    }
}