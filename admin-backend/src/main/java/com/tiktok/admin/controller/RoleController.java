package com.tiktok.admin.controller;

import com.tiktok.admin.entity.BkRoles;
import com.tiktok.admin.entity.dto.RoleDTO;
import com.tiktok.admin.service.RoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 角色管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    /**
     * 获取所有角色
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> getAllRoles() {
        try {
            List<BkRoles> roles = roleService.getAllRoles();
            return ResponseEntity.ok(roles);

        } catch (Exception e) {
            log.error("Failed to get all roles", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取角色列表失败"));
        }
    }

    /**
     * 获取角色列表（分页）
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> getRoles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        try {
            Pageable pageable = PageRequest.of(page, size);
            Page<RoleDTO> roles = roleService.getRolesWithPermissions(pageable);

            return ResponseEntity.ok(Map.of(
                "roles", roles.getContent(),
                "total", roles.getTotalElements(),
                "page", roles.getNumber(),
                "size", roles.getSize(),
                "totalPages", roles.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get roles page", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取角色列表失败"));
        }
    }

    /**
     * 获取角色详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> getRole(@PathVariable Long id) {
        try {
            RoleDTO role = roleService.getRoleDTOById(id).orElse(null);
            if (role == null) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(role);

        } catch (Exception e) {
            log.error("Failed to get role: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取角色详情失败"));
        }
    }

    /**
     * 创建角色
     */
    @PostMapping
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> createRole(@RequestBody CreateRoleRequest request) {
        try {
            BkRoles role = roleService.createRole(
                request.getRoleCode(),
                request.getRoleName(),
                request.getDescription(),
                request.getSortOrder()
            );

            return ResponseEntity.ok(Map.of(
                "message", "创建成功",
                "role", role
            ));

        } catch (Exception e) {
            log.error("Failed to create role", e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 更新角色
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> updateRole(
            @PathVariable Long id,
            @RequestBody UpdateRoleRequest request) {

        try {
            BkRoles role = roleService.updateRole(id, request.getRoleName(),
                request.getDescription(), request.getSortOrder());

            return ResponseEntity.ok(Map.of(
                "message", "更新成功",
                "role", role
            ));

        } catch (Exception e) {
            log.error("Failed to update role: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 删除角色
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> deleteRole(@PathVariable Long id) {
        try {
            roleService.deleteRole(id);
            return ResponseEntity.ok(Map.of("message", "删除成功"));

        } catch (Exception e) {
            log.error("Failed to delete role: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 为角色分配权限
     */
    @PostMapping("/{id}/permissions")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> assignPermissionsToRole(
            @PathVariable Long id,
            @RequestBody AssignPermissionsRequest request) {

        try {
            roleService.assignPermissionsToRole(id, request.getPermissionIds());
            return ResponseEntity.ok(Map.of("message", "权限分配成功"));

        } catch (Exception e) {
            log.error("Failed to assign permissions to role: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 创建角色请求DTO
     */
    public static class CreateRoleRequest {
        private String roleCode;
        private String roleName;
        private String description;
        private Integer sortOrder;

        // Getters and Setters
        public String getRoleCode() { return roleCode; }
        public void setRoleCode(String roleCode) { this.roleCode = roleCode; }

        public String getRoleName() { return roleName; }
        public void setRoleName(String roleName) { this.roleName = roleName; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public Integer getSortOrder() { return sortOrder; }
        public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    }

    /**
     * 更新角色请求DTO
     */
    public static class UpdateRoleRequest {
        private String roleName;
        private String description;
        private Integer sortOrder;

        // Getters and Setters
        public String getRoleName() { return roleName; }
        public void setRoleName(String roleName) { this.roleName = roleName; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public Integer getSortOrder() { return sortOrder; }
        public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    }

    /**
     * 分配权限请求DTO
     */
    public static class AssignPermissionsRequest {
        private List<Long> permissionIds;

        public List<Long> getPermissionIds() { return permissionIds; }
        public void setPermissionIds(List<Long> permissionIds) { this.permissionIds = permissionIds; }
    }
}