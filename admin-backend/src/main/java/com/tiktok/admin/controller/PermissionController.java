package com.tiktok.admin.controller;

import com.tiktok.admin.entity.BkPermissions;
import com.tiktok.admin.entity.dto.PermissionDTO;
import com.tiktok.admin.service.PermissionService;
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
 * 权限管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionService permissionService;

    /**
     * 获取所有权限
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> getAllPermissions() {
        try {
            List<BkPermissions> permissions = permissionService.getAllPermissions();
            return ResponseEntity.ok(permissions);

        } catch (Exception e) {
            log.error("Failed to get all permissions", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取权限列表失败"));
        }
    }

    /**
     * 获取权限列表（分页）
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> getPermissions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        try {
            Pageable pageable = PageRequest.of(page, size);
            Page<PermissionDTO> permissions = permissionService.getPermissionsWithStats(pageable);

            return ResponseEntity.ok(Map.of(
                "permissions", permissions.getContent(),
                "total", permissions.getTotalElements(),
                "page", permissions.getNumber(),
                "size", permissions.getSize(),
                "totalPages", permissions.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get permissions page", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取权限列表失败"));
        }
    }

    /**
     * 根据模块获取权限
     */
    @GetMapping("/module/{module}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> getPermissionsByModule(@PathVariable String module) {
        try {
            List<BkPermissions> permissions = permissionService.getPermissionsByModule(module);
            return ResponseEntity.ok(permissions);

        } catch (Exception e) {
            log.error("Failed to get permissions by module: {}", module, e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取模块权限失败"));
        }
    }

    /**
     * 获取所有模块
     */
    @GetMapping("/modules")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> getAllModules() {
        try {
            List<String> modules = permissionService.getAllModules();
            return ResponseEntity.ok(modules);

        } catch (Exception e) {
            log.error("Failed to get all modules", e);
            return ResponseEntity.badRequest().body(Map.of("error", "获取模块列表失败"));
        }
    }

    /**
     * 创建权限
     */
    @PostMapping
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> createPermission(@RequestBody CreatePermissionRequest request) {
        try {
            BkPermissions permission = permissionService.createPermission(
                request.getPermissionCode(),
                request.getPermissionName(),
                request.getDescription(),
                request.getModule(),
                request.getResource(),
                request.getAction()
            );

            return ResponseEntity.ok(Map.of(
                "message", "创建成功",
                "permission", permission
            ));

        } catch (Exception e) {
            log.error("Failed to create permission", e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 更新权限
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> updatePermission(
            @PathVariable Long id,
            @RequestBody UpdatePermissionRequest request) {

        try {
            BkPermissions permission = permissionService.updatePermission(id,
                request.getPermissionName(), request.getDescription(),
                request.getModule(), request.getResource(), request.getAction());

            return ResponseEntity.ok(Map.of(
                "message", "更新成功",
                "permission", permission
            ));

        } catch (Exception e) {
            log.error("Failed to update permission: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 删除权限
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system.admin')")
    public ResponseEntity<?> deletePermission(@PathVariable Long id) {
        try {
            permissionService.deletePermission(id);
            return ResponseEntity.ok(Map.of("message", "删除成功"));

        } catch (Exception e) {
            log.error("Failed to delete permission: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 创建权限请求DTO
     */
    public static class CreatePermissionRequest {
        private String permissionCode;
        private String permissionName;
        private String description;
        private String module;
        private String resource;
        private String action;

        // Getters and Setters
        public String getPermissionCode() { return permissionCode; }
        public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }

        public String getPermissionName() { return permissionName; }
        public void setPermissionName(String permissionName) { this.permissionName = permissionName; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getModule() { return module; }
        public void setModule(String module) { this.module = module; }

        public String getResource() { return resource; }
        public void setResource(String resource) { this.resource = resource; }

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }
    }

    /**
     * 更新权限请求DTO
     */
    public static class UpdatePermissionRequest {
        private String permissionName;
        private String description;
        private String module;
        private String resource;
        private String action;

        // Getters and Setters
        public String getPermissionName() { return permissionName; }
        public void setPermissionName(String permissionName) { this.permissionName = permissionName; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getModule() { return module; }
        public void setModule(String module) { this.module = module; }

        public String getResource() { return resource; }
        public void setResource(String resource) { this.resource = resource; }

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }
    }
}