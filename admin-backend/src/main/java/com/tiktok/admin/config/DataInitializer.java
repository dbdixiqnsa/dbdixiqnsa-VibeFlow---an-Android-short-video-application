package com.tiktok.admin.config;

import com.tiktok.admin.entity.BkPermissions;
import com.tiktok.admin.entity.BkRolePermissions;
import com.tiktok.admin.entity.BkRoles;
import com.tiktok.admin.repository.BkPermissionsRepository;
import com.tiktok.admin.repository.BkRolesRepository;
import com.tiktok.admin.repository.BkRolePermissionsRepository;
import com.tiktok.admin.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 数据初始化器 - 初始化RBAC权限系统
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final AuthService authService;
    private final BkRolesRepository rolesRepository;
    private final BkPermissionsRepository permissionsRepository;
    private final BkRolePermissionsRepository rolePermissionsRepository;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        log.info("开始初始化RBAC权限系统数据...");

        // 初始化角色
        initRoles();

        // 初始化权限
        initPermissions();

        // 初始化角色权限关联
        initRolePermissions();

        // 创建默认超级管理员
        authService.createDefaultAdminUser();

        log.info("RBAC权限系统数据初始化完成");
    }

    /**
     * 创建角色对象的辅助方法
     */
    private BkRoles createRole(String roleCode, String roleName, String description, Integer isSystem, Integer sortOrder) {
        BkRoles role = new BkRoles();
        role.setRoleCode(roleCode);
        role.setRoleName(roleName);
        role.setDescription(description);
        role.setIsSystem(isSystem);
        role.setSortOrder(sortOrder);
        return role;
    }

    /**
     * 创建权限对象的辅助方法
     */
    private BkPermissions createPermission(String permissionCode, String permissionName, String description,
                                         String module, String resource, String action) {
        BkPermissions permission = new BkPermissions();
        permission.setPermissionCode(permissionCode);
        permission.setPermissionName(permissionName);
        permission.setDescription(description);
        permission.setModule(module);
        permission.setResource(resource);
        permission.setAction(action);
        return permission;
    }

    /**
     * 初始化角色数据
     */
    private void initRoles() {
        if (rolesRepository.count() > 0) {
            log.info("角色数据已存在，跳过初始化");
            return;
        }

        log.info("初始化角色数据...");

        BkRoles[] roles = {
            createRole("super_admin", "超级管理员", "拥有系统所有权限", 1, 1),
            createRole("video_reviewer", "视频审核员", "负责视频内容审核", 0, 2),
            createRole("merchant_reviewer", "商家申请审批员", "负责商家开店申请审批", 0, 3),
            createRole("report_reviewer", "举报审核员", "负责用户举报处理", 0, 4),
            createRole("merchant", "商家", "已通过审核的商家用户", 0, 5)
        };

        for (BkRoles role : roles) {
            rolesRepository.save(role);
        }

        log.info("角色数据初始化完成");
    }

    /**
     * 初始化权限数据
     */
    private void initPermissions() {
        if (permissionsRepository.count() > 0) {
            log.info("权限数据已存在，跳过初始化");
            return;
        }

        log.info("初始化权限数据...");

        BkPermissions[] permissions = {
            // 用户管理权限
            createPermission("user.view", "查看用户", "查看用户信息", "user", "user", "view"),
            createPermission("user.update", "编辑用户", "编辑用户信息", "user", "user", "update"),
            createPermission("user.disable", "禁用用户", "禁用用户账户", "user", "user", "disable"),
            createPermission("user.enable", "启用用户", "启用用户账户", "user", "user", "enable"),

            // 视频管理权限
            createPermission("video.view", "查看视频", "查看视频信息", "video", "video", "view"),
            createPermission("video.audit", "审核视频", "审核视频内容", "video", "video", "audit"),
            createPermission("video.delete", "删除视频", "删除违规视频", "video", "video", "delete"),
            createPermission("video.feature", "推荐视频", "设置视频为推荐内容", "video", "video", "feature"),

            // 商家管理权限
            createPermission("merchant.view", "查看商家", "查看商家信息", "merchant", "merchant", "view"),
            createPermission("merchant.approve", "审批商家", "审批商家开店申请", "merchant", "merchant", "approve"),
            createPermission("merchant.reject", "拒绝商家", "拒绝商家开店申请", "merchant", "merchant", "reject"),
            createPermission("merchant.suspend", "暂停商家", "暂停商家运营", "merchant", "merchant", "suspend"),
            createPermission("merchant.restore", "恢复商家", "恢复商家运营", "merchant", "merchant", "restore"),

            // 举报管理权限
            createPermission("report.view", "查看举报", "查看举报信息", "report", "report", "view"),
            createPermission("report.process", "处理举报", "处理用户举报", "report", "report", "process"),
            createPermission("report.approve", "通过举报", "确认举报有效", "report", "report", "approve"),
            createPermission("report.reject", "驳回举报", "驳回无效举报", "report", "report", "reject"),

            // 系统管理权限
            createPermission("system.view", "查看系统", "查看系统信息", "system", "system", "view"),
            createPermission("system.admin", "管理后台", "管理后台用户和权限", "system", "admin", "manage"),
            createPermission("system.config", "系统配置", "修改系统配置", "system", "config", "update"),
            createPermission("system.logs", "查看日志", "查看系统日志", "system", "logs", "view")
        };

        for (BkPermissions permission : permissions) {
            permissionsRepository.save(permission);
        }

        log.info("权限数据初始化完成");
    }

    /**
     * 初始化角色权限关联
     */
    private void initRolePermissions() {
        if (rolePermissionsRepository.count() > 0) {
            log.info("角色权限关联数据已存在，跳过初始化");
            return;
        }

        log.info("初始化角色权限关联...");

        // 为超级管理员分配所有权限
        BkRoles superAdminRole = rolesRepository.findByRoleCode("super_admin").orElse(null);
        if (superAdminRole != null) {
            permissionsRepository.findAll().forEach(permission -> {
                BkRolePermissions rolePermission = new BkRolePermissions();
                rolePermission.setRoleId(superAdminRole.getId());
                rolePermission.setPermissionId(permission.getId());
                rolePermissionsRepository.save(rolePermission);
            });
        }

        // 为视频审核员分配相关权限
        assignPermissionsToRole("video_reviewer", "video.view", "video.audit", "video.delete", "video.feature", "user.view");

        // 为商家申请审批员分配相关权限
        assignPermissionsToRole("merchant_reviewer", "merchant.view", "merchant.approve", "merchant.reject", "user.view");

        // 为举报审核员分配相关权限
        assignPermissionsToRole("report_reviewer", "report.view", "report.process", "report.approve", "report.reject", "user.view", "video.view");

        // 为商家分配相关权限
        assignPermissionsToRole("merchant", "merchant.view", "user.view");

        log.info("角色权限关联初始化完成");
    }

    /**
     * 为角色分配权限的辅助方法
     */
    private void assignPermissionsToRole(String roleCode, String... permissionCodes) {
        BkRoles role = rolesRepository.findByRoleCode(roleCode).orElse(null);
        if (role == null) return;

        for (String permissionCode : permissionCodes) {
            permissionsRepository.findByPermissionCode(permissionCode).ifPresent(permission -> {
                BkRolePermissions rolePermission = new BkRolePermissions();
                rolePermission.setRoleId(role.getId());
                rolePermission.setPermissionId(permission.getId());
                rolePermissionsRepository.save(rolePermission);
            });
        }
    }
}